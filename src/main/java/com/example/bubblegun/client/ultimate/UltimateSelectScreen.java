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
    /** The smallest a card is; it grows to fit its text. */
    private static final int MIN_CARD_HEIGHT = 232;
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
    /** How much the panel is shrunk to fit the window (1 when it fits as designed). */
    private float fit = 1.0f;
    private int cardHeight = MIN_CARD_HEIGHT;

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
        cardHeight = MIN_CARD_HEIGHT;
        for (UltimateKind kind : UltimateKind.values()) {
            cardHeight = Math.max(cardHeight, ART_HEIGHT + 12 + textHeight(kind) + 10);
        }
        float needWidth = CARD_WIDTH * 2 + GAP + 24;
        float needHeight = cardHeight + 104;
        fit = Math.min(1.0f, Math.min(width / needWidth, height / needHeight));
        int buttonWidth = 160;
        int buttonTop = cardsTop() + cardHeight + 12;
        confirm = addDrawableChild(ButtonWidget.builder(Text.translatable("ultimate.bubblegun.screen.confirm"),
                button -> confirmChoice()).dimensions(Math.round((virtualWidth() - buttonWidth) / 2.0f * fit),
                Math.round(buttonTop * fit), Math.round(buttonWidth * fit), 20).build());
        updateButton();
        if (bubbles.isEmpty()) {
            for (int index = 0; index < 48; index++) {
                bubbles.add(newBubble(true));
            }
            sound("ultimate.ui_open", 1.0f);
            lastNanos = System.nanoTime();
        }
    }

    /** The panel's own width: the window's, in the panel's (possibly shrunk) units. */
    private int virtualWidth() {
        return Math.round(width / fit);
    }

    /** The panel's own height, in its units. */
    private int virtualHeight() {
        return Math.round(height / fit);
    }

    private int cardsTop() {
        return Math.max(44, (virtualHeight() - cardHeight - 50) / 2 + 12);
    }

    private int cardLeft(int index) {
        int total = CARD_WIDTH * 2 + GAP;
        return (virtualWidth() - total) / 2 + index * (CARD_WIDTH + GAP);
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
        int card = cardAt(mouseX / fit, mouseY / fit);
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
            if (mouseX >= left && mouseX < left + CARD_WIDTH && mouseY >= top && mouseY < top + cardHeight) {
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
            bubble[1] = cardsTop() + cardHeight * (0.3f + 0.5f * random.nextFloat());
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
        int newHover = cardAt(mouseX / fit, mouseY / fit);
        if (newHover != hovered && newHover >= 0 && confirmedAt < 0.0f) {
            sound("ultimate.ui_hover", 1.2f + newHover * 0.1f);
        }
        hovered = newHover;
        int width = virtualWidth();
        int height = virtualHeight();

        context.getMatrices().push();
        context.getMatrices().scale(fit, fit, 1.0f);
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
        context.drawCenteredTextWithShadow(textRenderer, keys, width / 2, cardsTop() + cardHeight + 38,
                alpha(0xFF8899AA, appear));
        context.getMatrices().pop();

        // The confirmation flash.
        context.getMatrices().push();
        context.getMatrices().scale(fit, fit, 1.0f);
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
        context.getMatrices().pop();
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
        context.fillGradient(left, top, left + CARD_WIDTH, top + cardHeight, alpha(0xFF0C1426, 0.92f * appear),
                alpha(darken(main, 0.18f), 0.92f * appear));
        frame(context, left, top, CARD_WIDTH, cardHeight, chosen ? rainbow(clock * 0.35f + index * 0.5f) : main,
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

    /** How tall a card's text is: name, subtitle, description, the three points and the looks. */
    private int textHeight(UltimateKind kind) {
        int inner = CARD_WIDTH - 16;
        int lines = textRenderer.wrapLines(Text.translatable("ultimate.bubblegun." + kind.id() + ".description"),
                inner).size();
        for (int line = 1; line <= 3; line++) {
            lines += textRenderer.wrapLines(Text.literal("• ").append(Text.translatable("ultimate.bubblegun."
                    + kind.id() + ".mechanic" + line)), inner).size();
        }
        lines += textRenderer.wrapLines(Text.translatable("ultimate.bubblegun." + kind.id() + ".visual"), inner)
                .size();
        return 11 + 14 + lines * 10 + 4 + 3;
    }

    /** Wrapped text; returns the line after it. */
    private int paragraph(DrawContext context, Text text, int x, int y, int maxWidth, int color) {
        for (OrderedText line : textRenderer.wrapLines(text, maxWidth)) {
            context.drawTextWithShadow(textRenderer, line, x, y, color);
            y += 10;
        }
        return y;
    }

    /**
     * A card's living picture: the illustration, brought to life over it in a four-second loop. Bubble Apocalypse:
     * sparks streaming down the meteor's trail, bubbles circling it, its glow pulsing, and a shock ring bursting
     * over the target. Abyssal Singularity: bubbles spiralling into the dark heart, its halo throbbing, the
     * accretion rings swelling and, at the end of the loop, the eruption ring. Everything stays inside the picture.
     */
    private void art(DrawContext context, int index, int x, int y, int width, int height, float appear) {
        if (RangerTextures.present(ART[index])) {
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, appear);
            context.drawTexture(ART[index], x, y, width, height, 0.0f, 0.0f, 1, 1, 1, 1);
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        } else {
            context.fillGradient(x, y, x + width, y + height, alpha(darken(MAIN[index], 0.35f), appear),
                    alpha(0xFF05070F, appear));
        }
        float loop = (clock % 4.0f) / 4.0f;
        if (index == 0) {
            int mx = x + Math.round(width * 0.55f);
            int my = y + Math.round(height * 0.27f);
            int glow = 46 + Math.round(6 * MathHelper.sin(clock * 3.0f));
            sprite(context, GLOW, x, y, width, height, mx, my, glow, glow, MAIN[0],
                    (0.22f + 0.08f * MathHelper.sin(clock * 3.0f)) * appear);
            for (int spark = 0; spark < 6; spark++) {
                float along = (clock * 0.7f + spark / 6.0f) % 1.0f;
                int sx = Math.round(x + width * (0.98f - 0.4f * along));
                int sy = Math.round(y + height * (0.02f + 0.24f * along));
                sprite(context, SPARK, x, y, width, height, sx, sy, 6, 6, SECOND[0], (1.0f - along) * appear);
            }
            for (int bubble = 0; bubble < 4; bubble++) {
                double angle = clock * 1.4 + bubble * Math.PI / 2.0;
                int bx = (int) Math.round(mx + Math.cos(angle) * 22);
                int by = (int) Math.round(my + Math.sin(angle) * 9);
                sprite(context, BUBBLE, x, y, width, height, bx, by, 5, 5, 0xFFFFFFFF, 0.85f * appear);
            }
            int gx = x + Math.round(width * 0.42f);
            int gy = y + Math.round(height * 0.86f);
            for (int ring = 0; ring < 2; ring++) {
                float share = (loop * 1.6f - ring * 0.25f) % 1.0f;
                if (share > 0.0f) {
                    int size = Math.round(20 + share * (width * 0.7f));
                    sprite(context, RING, x, y, width, height, gx, gy, size, Math.round(size * 0.28f),
                            ring == 0 ? MAIN[0] : SECOND[0], (1.0f - share) * 0.9f * appear);
                }
            }
        } else {
            int cx = x + Math.round(width * 0.43f);
            int cy = y + Math.round(height * 0.42f);
            float throb = 0.5f + 0.5f * MathHelper.sin(clock * 4.0f);
            sprite(context, GLOW, x, y, width, height, cx, cy, 58, 58, MAIN[1], (0.18f + 0.12f * throb) * appear);
            for (int disc = 0; disc < 2; disc++) {
                int size = Math.round(width * (0.62f + 0.06f * disc + 0.03f * throb));
                sprite(context, RING, x, y, width, height, cx, cy, size, Math.round(size * 0.24f),
                        disc == 0 ? SECOND[1] : THIRD[1], 0.35f * appear);
            }
            for (int bubble = 0; bubble < 10; bubble++) {
                float phase = (clock * 0.45f + bubble / 10.0f) % 1.0f;
                double angle = bubble * Math.PI * 2.0 / 10.0 + phase * 5.0;
                float reach = (1.0f - phase) * width * 0.45f;
                int bx = (int) Math.round(cx + Math.cos(angle) * reach);
                int by = (int) Math.round(cy + Math.sin(angle) * reach * 0.45);
                sprite(context, BUBBLE, x, y, width, height, bx, by, 5, 5, 0xFFFFFFFF,
                        appear * Math.min(1.0f, phase * 4.0f) * (1.0f - phase * 0.3f));
            }
            if (loop >= 0.85f) {
                float burst = (loop - 0.85f) / 0.15f;
                int size = Math.round(16 + burst * width * 0.95f);
                sprite(context, RING, x, y, width, height, cx, cy, size, Math.round(size * 0.55f), SECOND[1],
                        (1.0f - burst) * appear);
                sprite(context, GLOW, x, y, width, height, cx, cy, 40, 40, 0xFFFFFFFF, (1.0f - burst) * 0.7f * appear);
            }
        }
    }

    /**
     * A white sprite, tinted, centred on (cx, cy) and {@code w} by {@code h}, cut to the picture's bounds by
     * trimming the texture coordinates (so nothing spills over the card).
     */
    private static void sprite(DrawContext context, Identifier texture, int x, int y, int width, int height,
                               int cx, int cy, int w, int h, int color, float alpha) {
        if (!RangerTextures.present(texture) || alpha <= 0.0f || w <= 0 || h <= 0) {
            return;
        }
        int left = cx - w / 2;
        int top = cy - h / 2;
        int clipLeft = Math.max(left, x);
        int clipTop = Math.max(top, y);
        int clipRight = Math.min(left + w, x + width);
        int clipBottom = Math.min(top + h, y + height);
        if (clipRight <= clipLeft || clipBottom <= clipTop) {
            return;
        }
        // Texture coordinates of the visible part, in a w-by-h texture space.
        float u = clipLeft - left;
        float v = clipTop - top;
        RenderSystem.setShaderColor(((color >> 16) & 0xFF) / 255.0f, ((color >> 8) & 0xFF) / 255.0f,
                (color & 0xFF) / 255.0f, Math.min(1.0f, alpha));
        context.drawTexture(texture, clipLeft, clipTop, clipRight - clipLeft, clipBottom - clipTop, u, v,
                clipRight - clipLeft, clipBottom - clipTop, w, h);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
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
