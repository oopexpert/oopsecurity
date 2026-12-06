package de.oopexpert.security.adapters.outbound.system;

import de.oopexpert.security.domain.model.AuditEvent;
import de.oopexpert.security.ports.outbound.AuditPort;

import java.io.PrintStream;
import java.util.Objects;

public final class SystemLoggerAudit implements AuditPort, de.oopexpert.security.application.AuditEventListener {

    private static final String LOGGER_NAME = "de.oopexpert.security.audit";

    private final System.Logger logger;
    private final PrintStream jsonOutput;

    public SystemLoggerAudit() {
        this(System.getLogger(LOGGER_NAME));
    }

    public SystemLoggerAudit(System.Logger logger) {
        this.logger = Objects.requireNonNull(logger);
        this.jsonOutput = null;
    }

    private SystemLoggerAudit(PrintStream jsonOutput, boolean json) {
        this.logger = null;
        this.jsonOutput = Objects.requireNonNull(jsonOutput);
    }

    public static SystemLoggerAudit json(PrintStream output) {
        return new SystemLoggerAudit(output, true);
    }

    @Override
    public void publish(AuditEvent event) {
        Objects.requireNonNull(event, "event must not be null");
        if (jsonOutput != null) {
            String details = event.details().isEmpty() ? "" : ",\"details\":" + jsonString(event.details());
            jsonOutput.println("{\"type\":\"audit\",\"timestamp\":" + event.timestamp()
                    + ",\"principal\":" + jsonString(clean(event.principal()))
                    + ",\"action\":" + jsonString(event.action())
                    + ",\"target\":" + jsonString(clean(event.target()))
                    + ",\"outcome\":" + jsonString(event.outcome().name()) + details + "}");
            return;
        }
        System.Logger.Level level = switch (event.outcome()) {
            case ALLOWED, SUCCESS -> System.Logger.Level.INFO;
            case DENIED, FAILURE -> System.Logger.Level.WARNING;
        };
        String detailSuffix = event.details().isEmpty() ? "" : " details={5}";
        logger.log(level, "audit timestamp={0} principal={1} action={2} target={3} outcome={4}" + detailSuffix,
                String.valueOf(event.timestamp()),
                clean(event.principal()),
                event.action(),
                clean(event.target()),
                event.outcome(),
                clean(event.details()));
    }

    @Override
    public void onAuditEvent(AuditEvent event) {
        publish(event);
    }

    private static String clean(String value) {
        if (value == null) {
            return "-";
        }
        return value.replaceAll("\\p{Cntrl}", "_");
    }

    private static String jsonString(String value) {
        StringBuilder json = new StringBuilder("\"");
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            switch (character) {
                case '"' -> json.append("\\\"");
                case '\\' -> json.append("\\\\");
                case '\b' -> json.append("\\b");
                case '\f' -> json.append("\\f");
                case '\n' -> json.append("\\n");
                case '\r' -> json.append("\\r");
                case '\t' -> json.append("\\t");
                default -> {
                    if (character < 0x20) {
                        json.append(String.format("\\u%04x", (int) character));
                    } else {
                        json.append(character);
                    }
                }
            }
        }
        return json.append('"').toString();
    }
}
