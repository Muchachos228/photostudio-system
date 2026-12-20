package ru.ithub.app;

public record PhotoSessionInput(long clientId, String sessionType, String photographer, int minutes, boolean paid) {
}
