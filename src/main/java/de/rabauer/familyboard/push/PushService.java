package de.rabauer.familyboard.push;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.jboss.logging.Logger;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import de.rabauer.familyboard.FamilyConfig;
import de.rabauer.familyboard.model.AppSetting;
import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.model.PushSubscription;
import de.rabauer.familyboard.push.WebPushCrypto.VapidKeys;
import de.rabauer.familyboard.service.TimeService;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/** Sends Web Push messages to all browsers a user has subscribed. */
@ApplicationScoped
public class PushService {

    private static final Logger LOG = Logger.getLogger(PushService.class);
    private static final String PUBLIC_KEY = "vapid.public";
    private static final String PRIVATE_KEY = "vapid.private";

    @Inject
    FamilyConfig config;

    @Inject
    TimeService time;

    @Inject
    ObjectMapper json;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private volatile VapidKeys keys;

    public String publicKey() {
        return keys().publicKey();
    }

    VapidKeys keys() {
        if (keys == null) {
            synchronized (this) {
                if (keys == null) {
                    keys = loadOrCreateKeys();
                }
            }
        }
        return keys;
    }

    private VapidKeys loadOrCreateKeys() {
        if (config.push().publicKey().isPresent() && config.push().privateKey().isPresent()) {
            return new VapidKeys(config.push().publicKey().get(), config.push().privateKey().get());
        }
        return QuarkusTransaction.requiringNew().call(() -> {
            AppSetting pub = AppSetting.findById(PUBLIC_KEY);
            AppSetting priv = AppSetting.findById(PRIVATE_KEY);
            if (pub != null && priv != null) {
                return new VapidKeys(pub.value, priv.value);
            }
            VapidKeys generated = WebPushCrypto.generateVapidKeys();
            store(PUBLIC_KEY, generated.publicKey());
            store(PRIVATE_KEY, generated.privateKey());
            LOG.info("Generated a new VAPID key pair for Web Push");
            return generated;
        });
    }

    private static void store(String key, String value) {
        AppSetting setting = new AppSetting();
        setting.key = key;
        setting.value = value;
        setting.persist();
    }

    @Transactional
    public void subscribe(AppUser user, String endpoint, String p256dh, String auth) {
        if (endpoint == null || !endpoint.startsWith("https://") || p256dh == null || auth == null) {
            throw new IllegalArgumentException("Invalid subscription");
        }
        PushSubscription subscription = PushSubscription.find("endpoint", endpoint).firstResult();
        if (subscription == null) {
            subscription = new PushSubscription();
            subscription.endpoint = endpoint;
        }
        subscription.user = user;
        subscription.p256dh = p256dh;
        subscription.auth = auth;
        subscription.createdAt = time.instant();
        subscription.persist();
    }

    @Transactional
    public void unsubscribe(AppUser user, String endpoint) {
        PushSubscription.delete("user = ?1 and endpoint = ?2", user, endpoint);
    }

    /** Sends a notification to every subscription of the user; returns how many were delivered. */
    public int send(AppUser user, String title, String body, String url) {
        List<PushSubscription> subscriptions = QuarkusTransaction.requiringNew().call(() -> PushSubscription.listFor(user));
        if (subscriptions.isEmpty()) {
            return 0;
        }
        byte[] payload;
        try {
            payload = json.writeValueAsBytes(Map.of("title", title, "body", body, "url", url));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
        int delivered = 0;
        for (PushSubscription subscription : subscriptions) {
            if (deliver(subscription, payload)) {
                delivered++;
            }
        }
        return delivered;
    }

    private boolean deliver(PushSubscription subscription, byte[] payload) {
        try {
            long expires = time.instant().getEpochSecond() + 12 * 3600;
            HttpRequest request = HttpRequest.newBuilder(URI.create(subscription.endpoint))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", WebPushCrypto.vapidAuthorization(subscription.endpoint, keys(), config.push().subject(), expires))
                    .header("Content-Encoding", "aes128gcm")
                    .header("Content-Type", "application/octet-stream")
                    .header("TTL", "3600")
                    .header("Urgency", "high")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(WebPushCrypto.encrypt(payload, subscription.p256dh, subscription.auth)))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status == 404 || status == 410) {
                Long id = subscription.id;
                QuarkusTransaction.requiringNew().run(() -> PushSubscription.deleteById(id));
                LOG.infof("Removed expired push subscription %d", id);
                return false;
            }
            if (status >= 300) {
                LOG.warnf("Push service answered %d: %s", status, response.body());
                return false;
            }
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            LOG.warnf("Push delivery failed: %s", e.toString());
            return false;
        }
    }
}
