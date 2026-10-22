package de.rabauer.familyboard.push;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.util.Base64;

import org.junit.jupiter.api.Test;

import de.rabauer.familyboard.push.WebPushCrypto.VapidKeys;

class WebPushCryptoTest {

    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64D = Base64.getUrlDecoder();

    @Test
    void encryptedPayloadDecryptsWithTheBrowsersKeys() throws Exception {
        KeyPair browser = WebPushCrypto.newKeyPair();
        byte[] browserPublic = WebPushCrypto.rawPublic((ECPublicKey) browser.getPublic());
        byte[] auth = new byte[16];
        new SecureRandom().nextBytes(auth);
        byte[] payload = "{\"title\":\"Zimmer aufräumen\"}".getBytes(StandardCharsets.UTF_8);

        byte[] body = WebPushCrypto.encrypt(payload, B64.encodeToString(browserPublic), B64.encodeToString(auth));

        assertEquals(16 + 4 + 1 + 65 + payload.length + 1 + 16, body.length);
        assertArrayEquals(payload, WebPushCrypto.decrypt(body, (ECPrivateKey) browser.getPrivate(), browserPublic, auth));
    }

    @Test
    void vapidTokenIsSignedWithThePrivateKey() throws Exception {
        VapidKeys keys = WebPushCrypto.generateVapidKeys();
        assertEquals(65, B64D.decode(keys.publicKey()).length);

        String header = WebPushCrypto.vapidAuthorization("https://fcm.googleapis.com/fcm/send/abc", keys, "mailto:me@example.com", 1_900_000_000L);
        assertTrue(header.startsWith("vapid t="));
        assertTrue(header.endsWith(", k=" + keys.publicKey()));

        String jwt = header.substring("vapid t=".length(), header.indexOf(','));
        String[] parts = jwt.split("\\.");
        String claims = new String(B64D.decode(parts[1]), StandardCharsets.UTF_8);
        assertTrue(claims.contains("\"aud\":\"https://fcm.googleapis.com\""), claims);

        Signature verifier = Signature.getInstance("SHA256withECDSAinP1363Format");
        verifier.initVerify(WebPushCrypto.publicKey(B64D.decode(keys.publicKey())));
        verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
        assertTrue(verifier.verify(B64D.decode(parts[2])));
    }
}
