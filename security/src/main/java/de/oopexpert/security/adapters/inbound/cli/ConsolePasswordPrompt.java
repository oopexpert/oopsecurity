package de.oopexpert.security.adapters.inbound.cli;

import java.io.Console;
import java.io.PrintStream;
import java.util.Scanner;

final class ConsolePasswordPrompt implements PasswordPrompt {

    private final boolean silent;

    ConsolePasswordPrompt() {
        this(false);
    }

    ConsolePasswordPrompt(boolean silent) {
        this.silent = silent;
    }

    @Override
    public char[] readPassword(String prompt, Scanner fallbackInput, PrintStream output) {
        Console console = System.console();
        if (console != null && !silent) {
            char[] password = console.readPassword("%s", prompt);
            return password == null ? new char[0] : password;
        }
        if (!silent) {
            output.print(prompt);
            output.flush();
        }
        return fallbackInput.nextLine().toCharArray();
    }
}
