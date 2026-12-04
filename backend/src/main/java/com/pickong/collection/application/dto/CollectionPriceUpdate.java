package com.pickong.collection.application.dto;

public record CollectionPriceUpdate(Action action, Integer price) {
    public enum Action { KEEP, CLEAR, SET }

    public static CollectionPriceUpdate keep() {
        return new CollectionPriceUpdate(Action.KEEP, null);
    }

    public static CollectionPriceUpdate fromProvided(Integer price) {
        return new CollectionPriceUpdate(price == null ? Action.CLEAR : Action.SET, price);
    }

    public Integer applyTo(Integer current) {
        return switch (action) {
            case KEEP -> current;
            case CLEAR -> null;
            case SET -> price;
        };
    }
}
