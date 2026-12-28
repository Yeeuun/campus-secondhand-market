package com.campusmarket.m04order.service;

/** Checks order participation only. Identity must already be resolved by the caller. */
public final class OrderParticipantRules {
    private OrderParticipantRules() {
    }

    public static void requireView(Long actorId, Long buyerId, Long sellerId) {
        requireParticipant(actorId, buyerId, sellerId);
    }

    public static void requireCancel(Long actorId, Long buyerId, Long sellerId) {
        requireParticipant(actorId, buyerId, sellerId);
    }

    public static void requireCompleteConfirmation(Long actorId, Long buyerId, Long sellerId) {
        requireParticipant(actorId, buyerId, sellerId);
    }

    public static void requireAccept(Long actorId, Long sellerId) {
        requireSeller(actorId, sellerId);
    }

    public static void requireReject(Long actorId, Long sellerId) {
        requireSeller(actorId, sellerId);
    }

    private static void requireParticipant(Long actorId, Long buyerId, Long sellerId) {
        requireActor(actorId);
        requireOrderId(buyerId);
        requireOrderId(sellerId);
        if (!actorId.equals(buyerId) && !actorId.equals(sellerId)) {
            throw new ForbiddenException("Actor is not an order participant");
        }
    }

    private static void requireSeller(Long actorId, Long sellerId) {
        requireActor(actorId);
        requireOrderId(sellerId);
        if (!actorId.equals(sellerId)) {
            throw new ForbiddenException("Actor is not the order seller");
        }
    }

    private static void requireActor(Long actorId) {
        if (actorId == null) {
            throw new MissingIdentityException();
        }
    }

    private static void requireOrderId(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("Order participant ID is required");
        }
    }

    public static final class MissingIdentityException extends RuntimeException {
        public MissingIdentityException() {
            super("Current user identity is missing");
        }
    }

    public static final class ForbiddenException extends RuntimeException {
        public ForbiddenException(String message) {
            super(message);
        }
    }
}
