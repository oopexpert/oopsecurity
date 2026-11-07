package de.oopexpert.security.adapters.outbound.system;

import de.oopexpert.security.ports.outbound.ClockPort;

public final class SystemClock implements ClockPort {

    @Override
    public long currentTimeMillis() {
        return System.currentTimeMillis();
    }
}
