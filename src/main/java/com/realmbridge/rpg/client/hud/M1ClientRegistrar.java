package com.realmbridge.rpg.client.hud;

import com.realmbridge.rpg.client.input.RpgInputHandler;
import com.realmbridge.rpg.client.input.RpgKeyMappings;
import com.realmbridge.rpg.client.render.telegraph.TelegraphRenderer;
import com.realmbridge.rpg.client.render.vfx.AmbientAtmosphereController;
import com.realmbridge.rpg.client.render.vfx.RpgParticleProviders;
import com.realmbridge.rpg.client.render.vfx.VfxDefinitionManager;
import com.realmbridge.rpg.client.render.vfx.VfxEngine;
import com.realmbridge.rpg.client.render.vfx.VfxWorldRenderer;
import net.neoforged.bus.api.IEventBus;

/**
 * Unified two-line M1 client integration entrypoint for {@code RpgModClient}:
 * <pre>{@code
 * M1ClientRegistrar.registerModBus(modEventBus);
 * M1ClientRegistrar.registerGameBus(NeoForge.EVENT_BUS);
 * }</pre>
 */
public final class M1ClientRegistrar {
    private M1ClientRegistrar() {}

    /**
     * Registers all M1 mod-bus client listeners:
     * KeyMappings, ARPG HUD GuiLayer, 11 animated ParticleProviders, and VFX JSON reload listener.
     */
    public static void registerModBus(IEventBus modBus) {
        modBus.addListener(RpgKeyMappings::onRegisterKeyMappings);
        modBus.addListener(RpgHudRenderer::onRegisterGuiLayers);
        modBus.addListener(RpgParticleProviders::onRegisterParticleProviders);
        modBus.addListener(VfxDefinitionManager::onAddClientReloadListeners);
    }

    /**
     * Registers all M1 game-bus client listeners:
     * Combat input &amp; buffer ticks, left-click basic attack hook, logout cleanup, Boss bar override,
     * 5-shape ground telegraph renderer, VFX world renderer (slash/beam/shield/loot-beam/afterimage/FCT),
     * VFX tick driver, and damped camera shake.
     */
    public static void registerGameBus(IEventBus gameBus) {
        gameBus.addListener(RpgInputHandler::onClientTickPost);
        gameBus.addListener(RpgInputHandler::onInteractionKeyTriggered);
        gameBus.addListener(RpgInputHandler::onClientLoggingOut);

        gameBus.addListener(RpgHudRenderer::onRenderGuiLayerPre);

        gameBus.addListener(TelegraphRenderer::onRenderLevelStage);
        gameBus.addListener(VfxWorldRenderer::onRenderAfterTranslucentBlocks);
        gameBus.addListener(VfxWorldRenderer::onRenderAfterTranslucentParticles);

        gameBus.addListener(VfxEngine::onClientTickPost);
        gameBus.addListener(VfxEngine::onComputeCameraAngles);
        gameBus.addListener(AmbientAtmosphereController::onClientTickPost);
    }
}
