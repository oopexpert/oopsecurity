package de.oopexpert.security.adapters.inbound.cli;

import java.io.PrintStream;
import java.util.Scanner;

@FunctionalInterface
interface PasswordPrompt {

    char[] readPassword(String prompt, Scanner fallbackInput, PrintStream output);
}
