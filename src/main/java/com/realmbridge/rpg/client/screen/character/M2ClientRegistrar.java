package com.realmbridge.rpg.client.screen.character;

import com.realmbridge.rpg.client.screen.forge.ForgeAlchemyScreen;
import com.realmbridge.rpg.client.tooltip.RpgItemTooltipHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.bus.api.IEventBus;

/**
 * Unified client integration entrypoint for M2 UI Screens and Custom RPG Tooltip.
 *
 * <p>Integration points for {@code @m0-engine} inside {@code RpgModClient}:
 * <ul>
 *   <li>Call {@link #registerGameBus(IEventBus)} with {@code NeoForge.EVENT_BUS} to enable RPG Tooltips.</li>
 *   <li>Bind {@code RpgScreenOpener} keys {@code "character"} -> {@link #openCharacterScreen()},
 *       {@code "class_skill"} -> {@link #openClassSkillTreeScreen()},
 *       {@code "forge"} -> {@link #openForgeAlchemyScreen()}.</li>
 * </ul>
 */
public final class M2ClientRegistrar {
    private static final RpgItemTooltipHandler TOOLTIP_HANDLER = new RpgItemTooltipHandler();

    private M2ClientRegistrar() {}

    public static void registerGameBus(IEventBus gameBus) {
        gameBus.register(TOOLTIP_HANDLER);
    }

    public static Screen createCharacterScreen() {
        return new CharacterEquipmentScreen();
    }

    public static Screen createClassSkillTreeScreen() {
        return new ClassSkillTreeScreen();
    }

    public static Screen createForgeAlchemyScreen() {
        return new ForgeAlchemyScreen();
    }

    public static void openCharacterScreen() {
        Minecraft.getInstance().setScreen(createCharacterScreen());
    }

    public static void openClassSkillTreeScreen() {
        Minecraft.getInstance().setScreen(createClassSkillTreeScreen());
    }

    public static void openForgeAlchemyScreen() {
        Minecraft.getInstance().setScreen(createForgeAlchemyScreen());
    }
}
