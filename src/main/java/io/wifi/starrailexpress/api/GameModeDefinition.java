package io.wifi.starrailexpress.api;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;
import java.util.function.Supplier;

public record GameModeDefinition(GameMode registered, Supplier<? extends GameMode> factory) {
    public GameModeDefinition {
        Objects.requireNonNull(registered);
        Objects.requireNonNull(factory);
    }

    public ResourceLocation id() { return registered.identifier; }
    public Component name() { return registered.getName(); }
    public int minPlayerCount() { return registered.minPlayerCount; }
    public int defaultStartTime() { return registered.defaultStartTime; }

    public GameMode createRuntime() {
        GameMode runtime = Objects.requireNonNull(factory.get());
        if (!Objects.equals(id(), runtime.identifier)) {
            throw new IllegalArgumentException("Mode factory changed id: " + id() + " -> " + runtime.identifier);
        }
        return runtime;
    }
}
