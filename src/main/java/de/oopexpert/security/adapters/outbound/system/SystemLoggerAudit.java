package de.oopexpert.security.adapters.outbound.system;

import de.oopexpert.security.domain.model.AuditEvent;
import de.oopexpert.security.ports.outbound.AuditPort;

import java.util.Objects;

public final class SystemLoggerAudit implements AuditPort {

    private static final String LOGGER_NAME = "de.oopexpert.security.audit";

    private final System.Logger logger;

    public SystemLoggerAudit() {
        this(System.getLogger(LOGGER_NAME));
    }

    public SystemLoggerAudit(System.Logger logger) {
        this.logger = Objects.requireNonNull(logger);
    }

    @Override
    public void record(AuditEvent event) {
        Objects.requireNonNull(event, "event must not be null");
        System.Logger.Level level = switch (event.outcome()) {
            case ALLOWED, SUCCESS -> System.Logger.Level.INFO;
            case DENIED, FAILURE -> System.Logger.Level.WARNING;
        };
        logger.log(level, "audit timestamp={0} principal={1} action={2} target={3} outcome={4}",
                String.valueOf(event.timestamp()),
                clean(event.principal()),
                event.action(),
                clean(event.target()),
                event.outcome());
    }

    private static String clean(String value) {
        if (value == null) {
            return "-";
        }
        return value.replaceAll("\\p{Cntrl}", "_");
    }
}
