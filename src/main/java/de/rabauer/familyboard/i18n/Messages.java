package de.rabauer.familyboard.i18n;

import java.lang.reflect.Method;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import io.quarkus.qute.i18n.Localized;
import io.quarkus.qute.i18n.MessageBundles;

/** Access to the message bundle from Java code, e.g. for push notifications and error texts. */
public final class Messages {

    private Messages() {
    }

    public static AppMessages of(String language) {
        return "en".equals(language)
                ? MessageBundles.get(AppMessages.class, Localized.Literal.of("en"))
                : MessageBundles.get(AppMessages.class);
    }

    public static AppMessages of(Locale locale) {
        return of(locale.getLanguage());
    }

    /** Looks up a parameterless message by key; unknown keys are returned as they are. */
    public static String text(String key, Locale locale) {
        try {
            Method method = AppMessages.class.getMethod(key);
            return (String) method.invoke(of(locale));
        } catch (ReflectiveOperationException e) {
            return key;
        }
    }

    public static String time(LocalTime time) {
        return time == null ? "" : time.format(DateTimeFormatter.ofPattern("HH:mm"));
    }
}
