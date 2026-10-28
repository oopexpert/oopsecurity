package de.oopexpert.security.ports.inbound.command;

public record CreateUserCommand(String username, String password) {
}
