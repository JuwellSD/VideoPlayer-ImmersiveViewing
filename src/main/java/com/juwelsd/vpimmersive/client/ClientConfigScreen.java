package com.juwelsd.vpimmersive.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;

import java.util.ArrayList;
import java.util.List;

/** In-game client config screen opened from the Mods list "Config" button. */
public class ClientConfigScreen extends Screen {
    private static final int ACCENT = 0xFFFFCC55;
    private static final int TEXT = 0xFFF6F7FB;
    private static final int TEXT_DIM = 0xFF8A96A8;
    private static final int PANEL_BORDER = 0xFF4B5D78;

    private final Screen parent;
    private int rowX, rowY, rowW, rowH;
    private int doneX, doneY, doneW, doneH;

    public ClientConfigScreen(Screen parent) {
        super(Component.translatable("gui.videoplayer_immersiveviewing.config.title"));
        this.parent = parent;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0xC0101520);
        g.drawCenteredString(font, title, width / 2, 18, TEXT);

        rowW = Math.min(300, width - 40);
        rowX = (width - rowW) / 2;
        rowY = Math.max(40, height / 2 - 34);
        rowH = 22;
        boolean hover = mouseX >= rowX && mouseX < rowX + rowW && mouseY >= rowY && mouseY < rowY + rowH;
        boolean debug = ClientConfig.get().debug;
        g.fill(rowX, rowY, rowX + rowW, rowY + rowH, hover ? 0xFF2B3A55 : 0xFF1A2230);
        g.renderOutline(rowX, rowY, rowW, rowH, hover ? ACCENT : PANEL_BORDER);
        g.drawString(font, Component.translatable("gui.videoplayer_immersiveviewing.config.debug"), rowX + 8, rowY + 7, TEXT, true);
        Component state = Component.translatable(debug
                ? "gui.videoplayer_immersiveviewing.shortcut.on"
                : "gui.videoplayer_immersiveviewing.shortcut.off");
        g.drawString(font, state, rowX + rowW - 8 - font.width(state), rowY + 7, debug ? ACCENT : TEXT_DIM, true);

        doneW = 120;
        doneH = 20;
        doneX = (width - doneW) / 2;
        doneY = rowY + rowH + 18;
        boolean doneHover = mouseX >= doneX && mouseX < doneX + doneW && mouseY >= doneY && mouseY < doneY + doneH;
        g.fill(doneX, doneY, doneX + doneW, doneY + doneH, doneHover ? 0xFF2B3A55 : 0xFF1A2230);
        g.renderOutline(doneX, doneY, doneW, doneH, doneHover ? ACCENT : PANEL_BORDER);
        g.drawCenteredString(font, Component.translatable("gui.videoplayer_immersiveviewing.config.done"),
                doneX + doneW / 2, doneY + 6, doneHover ? ACCENT : TEXT);

        if (hover) {
            List<net.minecraft.util.FormattedCharSequence> lines = new ArrayList<>();
            lines.addAll(font.split(Component.translatable("gui.videoplayer_immersiveviewing.config.debug.desc"), 220));
            lines.addAll(font.split(Component.translatable("gui.videoplayer_immersiveviewing.config.debug.warn")
                    .withStyle(ChatFormatting.RED), 220));
            if (!lines.isEmpty()) setTooltipForNextRenderPass(lines);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) return super.mouseClicked(mx, my, button);
        if (mx >= rowX && mx < rowX + rowW && my >= rowY && my < rowY + rowH) {
            ClientConfig cfg = ClientConfig.get();
            cfg.debug = !cfg.debug;
            cfg.save();
            return true;
        }
        if (mx >= doneX && mx < doneX + doneW && my >= doneY && my < doneY + doneH) {
            onClose();
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreen(parent);
    }
}
