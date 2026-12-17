package com.miseru.starblades.client;

import com.miseru.starblades.BladeHandLayout;
import com.miseru.starblades.BladeMode;
import com.miseru.starblades.BladePackets;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public final class DihuiWheel extends Screen {
    private static final BladeMode[] MODES = {BladeMode.UNPREDICTABLE, BladeMode.CHEATING, BladeMode.ACCELERATE, BladeMode.REUNION};
    private static final double STEP = Math.PI * 2 / MODES.length;
    private final KeyBinding trigger;

    public DihuiWheel(KeyBinding trigger) {
        super(Text.literal("天杀星刀 · 断缘"));
        this.trigger = trigger;
    }

    @Override protected void init() {
        var window = client.getWindow();
        GLFW.glfwSetCursorPos(window.getHandle(), window.getWidth() / 2.0, window.getHeight() / 2.0);
    }

    @Override public boolean shouldPause() { return false; }

    private int sector(double x, double y) {
        double dx = x - width / 2, dy = y - height / 2;
        if (dx * dx + dy * dy < 16 * 16) return -1;
        return Math.floorMod((int)Math.floor((Math.atan2(dx, -dy) + STEP / 2) / STEP), MODES.length);
    }

    private boolean unlocked(int index) {
        return index >= 0 && (MetaVisual.selectionMask & (1 << MODES[index].ordinal())) != 0;
    }

    private boolean equipped() {
        return client.player != null && client.player.isAlive() && !client.player.isSpectator()
                && BladeHandLayout.usesBranchWheel(client.player);
    }

    @Override public void tick() {
        if (!equipped() || !client.isWindowFocused()) close();
    }

    private void confirm() {
        var window = client.getWindow();
        int index = sector(client.mouse.getX() * width / window.getWidth(),
                client.mouse.getY() * height / window.getHeight());
        if (equipped() && unlocked(index) && ClientPlayNetworking.canSend(BladePackets.Action.ID))
            ClientPlayNetworking.send(new BladePackets.Action(BladePackets.WHEEL_SELECTION + MODES[index].ordinal()));
        close();
    }

    @Override public boolean keyReleased(int key, int scan, int modifiers) {
        if (trigger.matchesKey(key, scan)) { confirm(); return true; }
        return super.keyReleased(key, scan, modifiers);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        if (trigger.matchesMouse(button)) { confirm(); return true; }
        return super.mouseReleased(x, y, button);
    }

    @Override public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        int cx = width / 2, cy = height / 2;
        int radius = Math.min(69, Math.min(height / 3, width / 4));
        int hover = sector(mouseX, mouseY);
        for (int i = 0; i < 120; i++) {
            double angle = i * Math.PI / 60;
            int index = (int)Math.floor((angle + STEP / 2) / STEP) % MODES.length;
            int x = cx + (int)Math.round(Math.sin(angle) * radius);
            int y = cy - (int)Math.round(Math.cos(angle) * radius);
            int color = !unlocked(index) ? 0x99546370 : index == hover ? 0xffffdf88 : 0xff88bdcf;
            ctx.fill(x-1,y-1,x+2,y+2,color);
        }
        for (int i = 0; i < MODES.length; i++) {
            int x = cx + (int)Math.round(Math.sin(i * STEP) * radius);
            int y = cy - (int)Math.round(Math.cos(i * STEP) * radius);
            String label = MODES[i].text().getString().replace("断缘：", "");
            int half = textRenderer.getWidth(label) / 2 + 5;
            ctx.fill(x-half,y-7,x+half,y+7,i==hover && unlocked(i)?0xef51402b:0xe81b2631);
            if(MODES[i].ordinal() == MetaVisual.mode) ctx.fill(x-half,y+6,x+half,y+7,0xff83e4ef);
            ctx.drawCenteredTextWithShadow(textRenderer,label,x,y-4,unlocked(i)?0xfff5f4ee:0xff83909b);
        }
        String hint = hover < 0 ? "指向技能" : unlocked(hover) ? "松开确认" : "尚未继承";
        ctx.drawCenteredTextWithShadow(textRenderer,hint,cx,cy-4,0xffffffff);
    }
}