package de.oopexpert.security.bootstrap;

import de.oopexpert.security.adapters.inbound.cli.SecurityCli;

public final class SecurityBootstrap {

    private SecurityBootstrap() {
    }

    public static void main(String[] args) {
        String configuredPassword = System.getenv("SECURITY_ADMIN_PASSWORD");
        SecurityAssembly assembly = SecurityAssembly.create(SecurityConfig.defaults().withInitialAdminPassword(
                configuredPassword == null || configuredPassword.isBlank() ? null : configuredPassword));
        boolean demo = args.length > 0 && "demo".equalsIgnoreCase(args[0]);
        if (!demo && configuredPassword == null) {
            assembly.initialAdminPassword().ifPresent(password -> System.out.println(
                    "Initialpasswort für security_admin: " + password
                            + " (muss beim ersten Login geändert werden: passwd <altes> <neues>)"));
        }
        if (demo) {
            SecurityDemo.run(assembly);
            return;
        }
        new SecurityCli(assembly.useCase(), assembly.rootTarget()).run();
    }
}
