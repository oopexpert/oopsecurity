package de.oopexpert.security.ports.inbound.command;

public record ChangeOwnPasswordCommand(String oldPassword, String newPassword) {
}