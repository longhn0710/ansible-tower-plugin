package org.jenkinsci.plugins.ansible_tower.util;

/*
    This class is intended for potential future use. All non-Jenkins logging in the other classes
    flow through here.
 */

import java.io.Serializable;
import java.io.PrintStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.logging.Level;
import java.util.logging.Logger;

public class TowerLogger implements Serializable {
    private static final long serialVersionUID = 1L;
    private static final Logger LOGGER = Logger.getLogger(TowerLogger.class.getName());
    private static final String PREFIX = "[Ansible-Tower] ";

    private boolean debugging = false;
    private transient PrintStream console;

    public TowerLogger() {
    }

    public TowerLogger(PrintStream console) {
        this.console = console;
    }

    public void setConsole(PrintStream console) { this.console = console; }
    public void setDebugging(boolean debugging) { this.debugging = debugging; }

    /**
     * @deprecated Use {@link #debug(String)} for diagnostic messages.
     */
    @Deprecated
    public void logMessage(String message) {
        debug(message);
    }

    public void debug(String message) {
        if(debugging) {
            log(Level.FINE, message);
        }
    }

    public void info(String message) {
        log(Level.INFO, message);
    }

    public void warning(String message) {
        log(Level.WARNING, message);
    }

    public void severe(String message) {
        log(Level.SEVERE, message);
    }

    public void consoleInfo(String message) {
        writeConsole("INFO", message);
    }

    public void consoleWarning(String message) {
        String safeMessage = sanitizeMessage(message);
        warning(safeMessage);
        writeConsole("WARNING", safeMessage);
    }

    public void consoleError(String message) {
        String safeMessage = sanitizeMessage(message);
        severe(safeMessage);
        writeConsole("ERROR", safeMessage);
    }

    private void writeConsole(String level, String message) {
        if(console != null) {
            console.println(PREFIX + level + ": " + sanitizeMessage(message));
        }
    }

    public static String sanitizeEndpoint(String endpoint) {
        if(endpoint == null) { return "unknown"; }
        int query = endpoint.indexOf('?');
        if(query < 0) { return endpoint; }
        StringBuilder sanitized = new StringBuilder(endpoint.substring(0, query));
        String[] parameters = endpoint.substring(query + 1).split("&");
        for(int i = 0; i < parameters.length; i++) {
            String name = parameters[i];
            int equals = name.indexOf('=');
            if(equals >= 0) { name = name.substring(0, equals); }
            sanitized.append(i == 0 ? '?' : '&').append(name).append("=<redacted>");
        }
        return sanitized.toString();
    }

    public static String sanitizeUrl(String value) {
        if(value == null) { return "unknown"; }
        try {
            URI uri = new URI(value);
            if(!uri.isAbsolute()) { return sanitizeEndpoint(value); }
            URI withoutUserInfo = new URI(uri.getScheme(), null, uri.getHost(), uri.getPort(),
                uri.getPath(), uri.getQuery(), null);
            return sanitizeEndpoint(withoutUserInfo.toString());
        } catch(URISyntaxException invalidUrl) {
            int scheme = value.indexOf("//");
            int at = value.indexOf('@', scheme + 2);
            if(scheme >= 0 && at > scheme + 2) {
                value = value.substring(0, scheme + 2) + "<redacted>@" + value.substring(at + 1);
            }
            return sanitizeEndpoint(value);
        }
    }

    public static String sanitizeMessage(String message) {
        if(message == null) { return "unknown error"; }
        StringBuilder sanitized = new StringBuilder(Math.min(message.length(), 8192));
        String[] lines = message.split("\\r?\\n", -1);
        for(int i = 0; i < lines.length; i++) {
            if(i > 0) { sanitized.append(' '); }
            String line = lines[i];
            int start = 0;
            while(start < line.length()) {
                int equals = line.indexOf('=', start);
                if(equals < 0) {
                    sanitized.append(line, start, line.length());
                    break;
                }
                int valueEnd = equals + 1;
                while(valueEnd < line.length() && line.charAt(valueEnd) != ','
                    && line.charAt(valueEnd) != '&' && !Character.isWhitespace(line.charAt(valueEnd))) {
                    valueEnd++;
                }
                String name = line.substring(start, equals);
                if(isSensitiveName(name)
                    || (start > 0 && (line.charAt(start - 1) == '?' || line.charAt(start - 1) == '&'))) {
                    sanitized.append(name).append("=<redacted>");
                } else {
                    sanitized.append(line, start, valueEnd);
                }
                start = valueEnd;
            }
        }
        return sanitized.length() > 8192 ? sanitized.substring(0, 8192) : sanitized.toString();
    }

    private static boolean isSensitiveName(String name) {
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        return lower.contains("authorization") || lower.contains("password")
            || lower.contains("token") || lower.contains("credential")
            || lower.contains("extra_vars");
    }

    public static void writeMessage(String message) {
        log(Level.INFO, message);
    }

    public static String reportUnexpected(String operation, RuntimeException failure) {
        String detail = operation + " failed unexpectedly: exception="
            + failure.getClass().getSimpleName()
            + ". See the Jenkins System Log for the sanitized stack trace.";
        RuntimeException sanitizedFailure = new RuntimeException(
            failure.getClass().getSimpleName() + " during " + operation);
        sanitizedFailure.setStackTrace(failure.getStackTrace());
        LOGGER.log(Level.SEVERE, PREFIX + detail, sanitizedFailure);
        return detail;
    }

    private static void log(Level level, String message) {
        LOGGER.log(level, "{0}{1}", new Object[] {PREFIX, sanitizeMessage(message)});
    }
}
