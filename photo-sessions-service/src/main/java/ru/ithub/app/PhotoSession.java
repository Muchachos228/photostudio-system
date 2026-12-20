package ru.ithub.app;

public record PhotoSession(long id, long clientId, String sessionType, String photographer, int minutes, boolean paid) {
}
