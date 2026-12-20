package com.juwelsd.vpimmersive.client;

import com.github.squi2rel.vp.video.ClientVideoArea;
import com.github.squi2rel.vp.video.ClientVideoScreen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Simple screen picker listing interactable screens in the current viewing area. */
public class ScreenSelectScreen extends Screen {
    private final ClientVideoArea area;
    private final List<ClientVideoScreen> screens;

    public ScreenSelectScreen(ClientVideoArea area) {
        super(Component.translatable("screen.videoplayer_immersiveviewing.select"));
        this.area = area;
        this.screens = ScreenLookup.screensIn(area);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0xC0101520);
        g.drawCenteredString(font, title, width / 2, 20, 0xFFF6F7FB);
        int y = 50;
        if (screens.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("screen.videoplayer_immersiveviewing.no_screen"), width / 2, y, 0xFF8A96A8);
            return;
        }
        int w = Math.min(280, width - 40);
        int x = (width - w) / 2;
        for (ClientVideoScreen s : screens) {
            boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + 22;
            g.fill(x, y, x + w, y + 22, hover ? 0xFF2B3A55 : 0xFF1A2230);
            g.renderOutline(x, y, w, 22, hover ? 0xFFFFCC55 : 0xFF4B5D78);
            boolean playing = s.player != null && s.getScreen() != null && s.getScreen().player != null;
            String label = s.name + (playing ? "  ●" : "  ○");
            g.drawString(font, label, x + 8, y + 7, 0xFFF6F7FB, true);
            y += 26;
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int y = 50;
        int w = Math.min(280, width - 40);
        int x = (width - w) / 2;
        for (ClientVideoScreen s : screens) {
            if (mx >= x && mx < x + w && my >= y && my < y + 22) {
                minecraft.setScreen(new ImmersiveScreenScreen(s, area));
                return true;
            }
            y += 26;
        }
        return super.mouseClicked(mx, my, button);
    }
}
