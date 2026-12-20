package com.example.bubblegun.client.ultimate;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.ranger.RangerTextures;
import com.example.bubblegun.ultimate.core.UltimateKind;
import com.example.bubblegun.ultimate.net.UltimateRequestPayload;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * The ultimate choice screen, shown when a player first enters a world (and on the menu key, {@code /ultimate menu}
 * or after an operator's reset). Two cards side by side, each in its ability's colours with a living picture of it
 * (the meteor falling and bursting; the singularity swelling, spinning and pulling bubbles in), its name, what it
 * does and how it looks. Bubbles rise behind everything, the panel swells in when it opens, the card under the
 * mouse lifts and glows, the chosen one shimmers, and confirming bursts it before the screen closes. Arrow keys
 * switch, Enter confirms. The choice is the server's to keep: it is saved with the player.
 */
@Environment(EnvType.CLIENT)
public final class UltimateSelectScreen extends Screen {

    private static final Identifier FRAME = texture("frame");
    private static final Identifier GLOW = texture("glow");
    private static final Identifier RING = texture("ring");
    private static final Identifier BUBBLE = texture("bubble");
    private static final Identifier SPARK = texture("spark");
    private static final Identifier[] ART = {texture("apocalypse_art"), texture("singularity_art")};
    private static final int[] MAIN = {0xFF6FE6FF, 0xFFB46BFF};
    private static final int[] SECOND = {0xFFFF86D8, 0xFF46F0E0};
    private static final int[] THIRD = {0xFFFFD86B, 0xFFFF7AD0};
    private static final int CARD_WIDTH = 196;
    private static final int CARD_HEIGHT = 232;
    private static final int ART_HEIGHT = 92;
    private static final int GAP = 16;
    private static final float OPEN_SECONDS = 0.45f;
    private static final float CONFIRM_SECONDS = 0.75f;

    private final boolean firstTime;
    private final List<float[]> bubbles = new ArrayList<>();
    private final Random random = Random.create();
    @Nullable
    private UltimateKind selected;
    private int hovered = -1;
    private float opened;
    private float confirmedAt = -1.0f;
    private float clock;
    private long lastNanos;
    private ButtonWidget confirm;

    /**
     * The screen.
     *
     * @param firstTime whether the player has no ultimate yet (the server asked on joining)
     */
    public UltimateSelectScreen(boolean firstTime) {
        super(Text.translatable("ultimate.bubblegun.screen.title"));
        this.firstTime = firstTime;
        this.selected = UltimateClientState.kind();
    }

    /** An ultimate's main colour. */
    public static int colorOf(UltimateKind kind) {
        return MAIN[kind.ordinal()];
    }

    @Override
    protected void init() {
        int buttonWidth = 160;
        confirm = addDrawableChild(ButtonWidget.builder(Text.translatable("ultimate.bubblegun.screen.confirm"),
                button -> confirmChoice()).dimensions((width - buttonWidth) / 2, cardsTop() + CARD_HEIGHT + 12,
                buttonWidth, 20).build());
        updateButton();
        if (bubbles.isEmpty()) {
            for (int index = 0; index < 48; index++) {
                bubbles.add(newBubble(true));
            }
            sound("ultimate.ui_open", 1.0f);
            lastNanos = System.nanoTime();
        }
    }

    private int cardsTop() {
        return Math.max(40, (height - CARD_HEIGHT - 40) / 2 + 8);
    }

    private int cardLeft(int index) {
        int total = CARD_WIDTH * 2 + GAP;
        return (width - total) / 2 + index * (CARD_WIDTH + GAP);
    }

    private void updateButton() {
        if (confirm == null) {
            return;
        }
        UltimateKind current = UltimateClientState.kind();
        boolean locked = current != null && !UltimateClientState.rechoose() && selected != current;
        confirm.active = selected != null && confirmedAt < 0.0f && !locked && selected != current;
        confirm.setMessage(selected != null && selected == current
                ? Text.translatable("ultimate.bubblegun.screen.current")
                : locked ? Text.translatable("ultimate.bubblegun.screen.locked")
                : Text.translatable("ultimate.bubblegun.screen.confirm"));
    }

    // ------------------------------------------------------------------------------------------------ Input.

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int card = cardAt(mouseX, mouseY);
        if (card >= 0 && confirmedAt < 0.0f) {
            UltimateKind kind = UltimateKind.byIndex(card);
            if (kind != selected) {
                selected = kind;
                sound("ultimate.ui_select", 1.0f + card * 0.12f);
                updateButton();
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (confirmedAt < 0.0f && (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_RIGHT)) {
            selected = keyCode == GLFW.GLFW_KEY_LEFT ? UltimateKind.BUBBLE_APOCALYPSE
                    : UltimateKind.ABYSSAL_SINGULARITY;
            sound("ultimate.ui_select", 1.0f);
            updateButton();
            return true;
        }
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) && confirm != null
                && confirm.active) {
            confirmChoice();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private int cardAt(double mouseX, double mouseY) {
        int top = cardsTop();
        for (int index = 0; index < 2; index++) {
            int left = cardLeft(index);
            if (mouseX >= left && mouseX < left + CARD_WIDTH && mouseY >= top && mouseY < top + CARD_HEIGHT) {
                return index;
            }
        }
        return -1;
    }

    private void confirmChoice() {
        if (selected == null || confirmedAt >= 0.0f) {
            return;
        }
        ClientPlayNetworking.send(new UltimateRequestPayload(UltimateRequestPayload.CHOOSE, selected.ordinal(), 0.0,
                0.0, 0.0));
        confirmedAt = clock;
        sound("ultimate.ui_confirm", 1.0f);
        updateButton();
        // A burst of bubbles from the chosen card.
        for (int index = 0; index < 40; index++) {
            float[] bubble = newBubble(false);
            bubble[0] = cardLeft(selected.ordinal()) + CARD_WIDTH * random.nextFloat();
            bubble[1] = cardsTop() + CARD_HEIGHT * (0.3f + 0.5f * random.nextFloat());
            bubble[3] = -40.0f - random.nextFloat() * 90.0f;
            bubbles.add(bubble);
        }
    }

    @Override
    public void tick() {
        if (confirmedAt >= 0.0f && clock - confirmedAt > CONFIRM_SECONDS) {
            close();
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void close() {
        if (firstTime && UltimateClientState.kind() == null && confirmedAt < 0.0f && client != null
                && client.player != null) {
            client.player.sendMessage(Text.translatable("ultimate.bubblegun.screen.later",
                    UltimateInput.menuKeyName()).formatted(Formatting.GRAY), false);
        }
        super.close();
    }

    // ---------------------------------------------------------------------------------------------- Drawing.

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        long nanos = System.nanoTime();
        float step = lastNanos == 0L ? 0.0f : Math.min(0.1f, (nanos - lastNanos) / 1.0e9f);
        lastNanos = nanos;
        clock += step;
        opened = Math.min(1.0f, opened + step / OPEN_SECONDS);
        context.fillGradient(0, 0, width, height, 0xE0060A18, 0xF0140A24);
        RenderSystem.enableBlend();
        // Big soft glows drifting behind, in both abilities' colours.
        for (int index = 0; index < 4; index++) {
            float x = width * (0.2f + 0.6f * (0.5f + 0.5f * MathHelper.sin(clock * 0.13f + index * 1.7f)));
            float y = height * (0.25f + 0.5f * (0.5f + 0.5f * MathHelper.cos(clock * 0.11f + index * 2.3f)));
            int size = 160 + index * 30;
            UltimateHud.tinted(context, GLOW, (int) x - size / 2, (int) y - size / 2, size, MAIN[index % 2],
                    0.16f * opened);
        }
        // Rising bubbles.
        for (int index = 0; index < bubbles.size(); index++) {
            float[] bubble = bubbles.get(index);
            bubble[1] += bubble[3] * step;
            bubble[0] += MathHelper.sin(clock * bubble[4] + index) * 8.0f * step;
            if (bubble[1] < -bubble[2]) {
                if (bubbles.size() > 48) {
                    bubbles.remove(index--);
                    continue;
                }
                float[] fresh = newBubble(false);
                System.arraycopy(fresh, 0, bubble, 0, bubble.length);
            }
            UltimateHud.tinted(context, BUBBLE, (int) bubble[0], (int) bubble[1], (int) bubble[2], 0xFFFFFFFF,
                    0.55f * opened);
        }
        RenderSystem.disableBlend();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        float appear = ease(opened);
        int newHover = cardAt(mouseX, mouseY);
        if (newHover != hovered && newHover >= 0 && confirmedAt < 0.0f) {
            sound("ultimate.ui_hover", 1.2f + newHover * 0.1f);
        }
        hovered = newHover;

        context.getMatrices().push();
        float scale = 0.9f + 0.1f * appear;
        context.getMatrices().translate(width / 2.0f, height / 2.0f, 0.0f);
        context.getMatrices().scale(scale, scale, 1.0f);
        context.getMatrices().translate(-width / 2.0f, -height / 2.0f, 0.0f);

        Text title = Text.translatable("ultimate.bubblegun.screen.title");
        context.getMatrices().push();
        context.getMatrices().translate(width / 2.0f, cardsTop() - 30.0f, 0.0f);
        context.getMatrices().scale(2.0f, 2.0f, 1.0f);
        int titleWidth = textRenderer.getWidth(title);
        int shimmer = rainbow(clock * 0.2f);
        context.drawTextWithShadow(textRenderer, title, -titleWidth / 2, -4, alpha(shimmer, appear));
        context.getMatrices().pop();
        Text subtitle = Text.translatable(firstTime ? "ultimate.bubblegun.screen.subtitle_first"
                : "ultimate.bubblegun.screen.subtitle");
        context.drawCenteredTextWithShadow(textRenderer, subtitle, width / 2, cardsTop() - 14,
                alpha(0xFFC8D6E8, appear));

        for (int index = 0; index < 2; index++) {
            card(context, index, appear);
        }
        Text keys = Text.translatable("ultimate.bubblegun.screen.keys", UltimateInput.castKeyName(),
                UltimateInput.menuKeyName());
        context.drawCenteredTextWithShadow(textRenderer, keys, width / 2, cardsTop() + CARD_HEIGHT + 38,
                alpha(0xFF8899AA, appear));
        context.getMatrices().pop();

        // The confirmation flash.
        if (confirmedAt >= 0.0f) {
            float since = (clock - confirmedAt) / CONFIRM_SECONDS;
            if (since < 1.0f && selected != null) {
                RenderSystem.enableBlend();
                int size = (int) (120 + 520 * since);
                int cx = cardLeft(selected.ordinal()) + CARD_WIDTH / 2;
                int cy = cardsTop() + ART_HEIGHT / 2 + 10;
                UltimateHud.tinted(context, RING, cx - size / 2, cy - size / 2, size, MAIN[selected.ordinal()],
                        1.0f - since);
                UltimateHud.tinted(context, GLOW, cx - size / 3, cy - size / 3, size * 2 / 3, 0xFFFFFFFF,
                        0.8f * (1.0f - since));
                RenderSystem.disableBlend();
            }
        }
    }

    /** One ability's card. */
    private void card(DrawContext context, int index, float appear) {
        UltimateKind kind = UltimateKind.byIndex(index);
        if (kind == null) {
            return;
        }
        boolean chosen = selected == kind;
        boolean hover = hovered == index && confirmedAt < 0.0f;
        boolean current = UltimateClientState.kind() == kind;
        int left = cardLeft(index);
        int top = cardsTop() - (hover ? 3 : 0) + Math.round((1.0f - appear) * 24.0f * (index == 0 ? 1 : -1));
        int main = MAIN[index];
        float lit = chosen ? 1.0f : hover ? 0.7f : 0.35f;

        RenderSystem.enableBlend();
        UltimateHud.tinted(context, GLOW, left - 40, top - 40, CARD_WIDTH + 80, main,
                (0.12f + 0.25f * lit) * appear);
        context.fillGradient(left, top, left + CARD_WIDTH, top + CARD_HEIGHT, alpha(0xFF0C1426, 0.92f * appear),
                alpha(darken(main, 0.18f), 0.92f * appear));
        frame(context, left, top, CARD_WIDTH, CARD_HEIGHT, chosen ? rainbow(clock * 0.35f + index * 0.5f) : main,
                (0.45f + 0.55f * lit) * appear);
        art(context, index, left + 6, top + 6, CARD_WIDTH - 12, ART_HEIGHT, appear);
        RenderSystem.disableBlend();

        int y = top + ART_HEIGHT + 12;
        Text name = Text.translatable("ultimate.bubblegun." + kind.id() + ".name").formatted(Formatting.BOLD);
        context.drawCenteredTextWithShadow(textRenderer, name, left + CARD_WIDTH / 2, y, alpha(main, appear));
        y += 11;
        context.drawCenteredTextWithShadow(textRenderer,
                Text.translatable("ultimate.bubblegun." + kind.id() + ".subtitle"), left + CARD_WIDTH / 2, y,
                alpha(SECOND[index], appear));
        y += 14;
        y = paragraph(context, Text.translatable("ultimate.bubblegun." + kind.id() + ".description"), left + 8, y,
                CARD_WIDTH - 16, alpha(0xFFD8E2EE, appear));
        y += 4;
        for (int line = 1; line <= 3; line++) {
            Text bullet = Text.literal("• ").append(Text.translatable("ultimate.bubblegun." + kind.id()
                    + ".mechanic" + line));
            y = paragraph(context, bullet, left + 8, y, CARD_WIDTH - 16, alpha(THIRD[index], appear));
        }
        y += 3;
        paragraph(context, Text.translatable("ultimate.bubblegun." + kind.id() + ".visual"), left + 8, y,
                CARD_WIDTH - 16, alpha(0xFF9FB0C4, appear));
        if (current) {
            Text badge = Text.translatable("ultimate.bubblegun.screen.badge");
            int badgeWidth = textRenderer.getWidth(badge) + 8;
            context.fill(left + CARD_WIDTH - badgeWidth - 6, top + 8, left + CARD_WIDTH - 6, top + 20,
                    alpha(main, 0.85f * appear));
            context.drawTextWithShadow(textRenderer, badge, left + CARD_WIDTH - badgeWidth - 2, top + 10,
                    alpha(0xFF0A0F1C, appear));
        }
    }

    /** Wrapped text; returns the line after it. */
    private int paragraph(DrawContext context, Text text, int x, int y, int maxWidth, int color) {
        for (OrderedText line : textRenderer.wrapLines(text, maxWidth)) {
            context.drawTextWithShadow(textRenderer, line, x, y, color);
            y += 10;
        }
        return y;
    }

    /** A card's living picture: the illustration with the ability played out over it, looping. */
    private void art(DrawContext context, int index, int x, int y, int width, int height, float appear) {
        if (RangerTextures.present(ART[index])) {
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, appear);
            context.drawTexture(ART[index], x, y, width, height, 0.0f, 0.0f, 1, 1, 1, 1);
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        } else {
            context.fillGradient(x, y, x + width, y + height, alpha(darken(MAIN[index], 0.35f), appear),
                    alpha(0xFF05070F, appear));
        }
        context.enableScissor(x, y, x + width, y + height);
        float loop = (clock % 4.0f) / 4.0f;
        int cx = x + width / 2;
        int ground = y + height - 12;
        if (index == 0) {
            // The meteor: forms, falls, bursts into rings and a spray of smaller bubbles.
            if (loop < 0.62f) {
                float fall = Math.max(0.0f, (loop - 0.18f) / 0.44f);
                float form = Math.min(1.0f, loop / 0.18f);
                int size = (int) (14 + 26 * form);
                int my = (int) (y + 14 + (ground - y - 28) * fall * fall);
                int mx = (int) (cx + 30 - 30 * fall);
                UltimateHud.tinted(context, GLOW, mx - size, my - size, size * 2, MAIN[0], 0.55f * appear);
                UltimateHud.tinted(context, BUBBLE, mx - size / 2, my - size / 2, size, 0xFFFFFFFF, appear);
                for (int trail = 1; trail <= 4; trail++) {
                    int ty = my - trail * 7;
                    int tx = mx + trail * 4;
                    UltimateHud.tinted(context, BUBBLE, tx - 3, ty - 3, 6, SECOND[0], 0.6f * appear * fall);
                }
            } else {
                float burst = (loop - 0.62f) / 0.38f;
                for (int ring = 0; ring < 3; ring++) {
                    float share = Math.max(0.0f, burst - ring * 0.12f);
                    int size = (int) (10 + share * 150);
                    UltimateHud.tinted(context, RING, cx - size / 2, ground - size / 4, size, ring == 1
                            ? SECOND[0] : MAIN[0], (1.0f - share) * appear);
                }
                for (int shard = 0; shard < 10; shard++) {
                    double angle = Math.PI * (0.1 + 0.8 * shard / 9.0);
                    float reach = burst * (40 + shard * 4);
                    int sx = (int) (cx + Math.cos(angle) * reach * (shard % 2 == 0 ? 1 : -1));
                    int sy = (int) (ground - Math.sin(angle) * reach + 60 * burst * burst);
                    UltimateHud.tinted(context, SPARK, sx - 4, sy - 4, 8, rainbow(shard / 10.0f),
                            (1.0f - burst) * appear);
                }
                UltimateHud.tinted(context, GLOW, cx - 40, ground - 40, 80, 0xFFFFFFFF,
                        Math.max(0.0f, 1.0f - burst * 3.0f) * appear);
            }
        } else {
            // The singularity: swells, spins, pulls bubbles in, collapses and erupts.
            int cy = y + height / 2 - 4;
            float swell = loop < 0.7f ? Math.min(1.0f, loop / 0.35f) : Math.max(0.0f, 1.0f - (loop - 0.7f) / 0.12f);
            int size = (int) (8 + 34 * swell);
            UltimateHud.tinted(context, GLOW, cx - size, cy - size, size * 2, MAIN[1], 0.6f * appear);
            context.fill(cx - size / 3, cy - size / 3, cx + size / 3, cy + size / 3, alpha(0xFF05000C, appear));
            for (int ring = 0; ring < 3; ring++) {
                int ringSize = (int) (size * (1.2 + ring * 0.35));
                UltimateHud.tinted(context, RING, cx - ringSize / 2, cy - ringSize / 2, ringSize,
                        ring == 1 ? SECOND[1] : THIRD[1], 0.8f * appear * swell);
            }
            for (int bubble = 0; bubble < 8; bubble++) {
                float phase = (clock * 0.5f + bubble / 8.0f) % 1.0f;
                double angle = bubble * Math.PI / 4.0 + phase * 4.0;
                float reach = (1.0f - phase) * 70.0f;
                int bx = (int) (cx + Math.cos(angle) * reach);
                int by = (int) (cy + Math.sin(angle) * reach * 0.6);
                UltimateHud.tinted(context, BUBBLE, bx - 3, by - 3, 6, 0xFFFFFFFF, appear * Math.min(1.0f,
                        phase * 3.0f));
            }
            if (loop >= 0.82f) {
                float burst = (loop - 0.82f) / 0.18f;
                int wave = (int) (20 + burst * 200);
                UltimateHud.tinted(context, RING, cx - wave / 2, cy - wave / 2, wave, SECOND[1],
                        (1.0f - burst) * appear);
                UltimateHud.tinted(context, GLOW, cx - 50, cy - 50, 100, 0xFFFFFFFF, (1.0f - burst) * appear);
            }
        }
        context.disableScissor();
    }

    /** A soap-film frame round a card: the frame texture's edges if present, else a plain glowing border. */
    private void frame(DrawContext context, int x, int y, int width, int height, int color, float alpha) {
        if (RangerTextures.present(FRAME)) {
            RenderSystem.setShaderColor(((color >> 16) & 0xFF) / 255.0f, ((color >> 8) & 0xFF) / 255.0f,
                    (color & 0xFF) / 255.0f, alpha);
            int corner = 8;
            int texture = 32;
            context.drawTexture(FRAME, x, y, corner, corner, 0.0f, 0.0f, corner, corner, texture, texture);
            context.drawTexture(FRAME, x + width - corner, y, corner, corner, texture - corner, 0.0f, corner, corner,
                    texture, texture);
            context.drawTexture(FRAME, x, y + height - corner, corner, corner, 0.0f, texture - corner, corner,
                    corner, texture, texture);
            context.drawTexture(FRAME, x + width - corner, y + height - corner, corner, corner, texture - corner,
                    texture - corner, corner, corner, texture, texture);
            context.drawTexture(FRAME, x + corner, y, width - corner * 2, corner, corner, 0.0f, texture - corner * 2,
                    corner, texture, texture);
            context.drawTexture(FRAME, x + corner, y + height - corner, width - corner * 2, corner, corner,
                    texture - corner, texture - corner * 2, corner, texture, texture);
            context.drawTexture(FRAME, x, y + corner, corner, height - corner * 2, 0.0f, corner, corner,
                    texture - corner * 2, texture, texture);
            context.drawTexture(FRAME, x + width - corner, y + corner, corner, height - corner * 2, texture - corner,
                    corner, corner, texture - corner * 2, texture, texture);
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            return;
        }
        int edge = alpha(color, alpha);
        context.fill(x, y, x + width, y + 1, edge);
        context.fill(x, y + height - 1, x + width, y + height, edge);
        context.fill(x, y, x + 1, y + height, edge);
        context.fill(x + width - 1, y, x + width, y + height, edge);
    }

    /** A fresh bubble: x, y, size, speed (negative rises), wobble. */
    private float[] newBubble(boolean anywhere) {
        float size = 4 + random.nextFloat() * 12;
        float y = anywhere ? random.nextFloat() * Math.max(1, height) : height + size;
        return new float[]{random.nextFloat() * Math.max(1, width), y, size, -(10 + random.nextFloat() * 28),
                0.6f + random.nextFloat()};
    }

    private void sound(String name, float pitch) {
        MinecraftClient minecraft = MinecraftClient.getInstance();
        Identifier id = Identifier.of(BubbleGunMod.MOD_ID, name);
        float volume = UltimateClientConfig.get().loudness();
        if (volume > 0.0f) {
            minecraft.getSoundManager().play(PositionedSoundInstance.master(SoundEvent.of(id), pitch, volume));
        }
    }

    private static Identifier texture(String name) {
        return Identifier.of(BubbleGunMod.MOD_ID, "textures/gui/ultimate/" + name + ".png");
    }

    private static float ease(float share) {
        float t = Math.max(0.0f, Math.min(1.0f, share));
        return 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
    }

    private static int alpha(int color, float share) {
        int base = (color >>> 24) & 0xFF;
        return (Math.round(base * Math.max(0.0f, Math.min(1.0f, share))) << 24) | (color & 0xFFFFFF);
    }

    private static int darken(int color, float share) {
        int r = Math.round(((color >> 16) & 0xFF) * share);
        int g = Math.round(((color >> 8) & 0xFF) * share);
        int b = Math.round((color & 0xFF) * share);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int rainbow(float hue) {
        return 0xFF000000 | MathHelper.hsvToRgb(((hue % 1.0f) + 1.0f) % 1.0f, 0.55f, 1.0f);
    }
}
