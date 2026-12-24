package com.example.bubblegun.client.ultimate;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ultimate.core.UltimateKind;
import com.example.bubblegun.ultimate.net.UltimateRequestPayload;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/** Radial ability picker. U opens it; choose a sector and confirm, then X aims/casts the selected ultimate. */
@Environment(EnvType.CLIENT)
public final class UltimateWheelScreen extends Screen {
    private static final Identifier RING = Identifier.of(BubbleGunMod.MOD_ID, "textures/gui/ultimate/ring.png");
    private static final Identifier GLOW = Identifier.of(BubbleGunMod.MOD_ID, "textures/gui/ultimate/glow.png");
    private static final Identifier BUBBLE = Identifier.of(BubbleGunMod.MOD_ID, "textures/gui/ultimate/bubble.png");
    private static final float TAU = (float) (Math.PI * 2.0);
    private final boolean firstTime;
    @Nullable private UltimateKind selected;
    private int hovered = -1;
    private float clock;
    private float open = 0.0f;
    private float confirmed = -1.0f;

    public UltimateWheelScreen(boolean firstTime) {
        super(Text.translatable("ultimate.bubblegun.screen.title"));
        this.firstTime = firstTime;
        selected = UltimateClientState.kind();
        if (selected == null) {
            for (UltimateKind kind : UltimateKind.values()) {
                if (UltimateClientState.available(kind)) { selected = kind; break; }
            }
        }
    }

    private int cx() { return width / 2; }
    private int cy() { return height / 2; }
    private int radius() { return Math.max(76, Math.min(118, Math.min(width, height) / 3)); }
    private float angle(int index) { return -((float)Math.PI / 2.0f) + index * TAU / UltimateKind.values().length; }
    private int sx(int index) { return cx() + Math.round(MathHelper.cos(angle(index)) * radius()); }
    private int sy(int index) { return cy() + Math.round(MathHelper.sin(angle(index)) * radius()); }

    @Override public boolean shouldPause() { return false; }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        clock += delta;
        open = Math.min(1.0f, open + 0.12f);
        context.fillGradient(0, 0, width, height, 0xD9070C19, 0xEE090719);
        int r = radius();
        RenderSystem.enableBlend();
        UltimateHud.tinted(context, GLOW, cx()-r-72, cy()-r-72, (r+72)*2, 0xFF4DDCF0, 0.18f*open);
        UltimateHud.tinted(context, RING, cx()-r-35, cy()-r-35, (r+35)*2, 0xFFB6EFFF, 0.48f*open);
        RenderSystem.disableBlend();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        hovered = sectorAt(mouseX, mouseY);
        if (hovered >= 0) {
            UltimateKind k = UltimateKind.byIndex(hovered);
            if (k != null && UltimateClientState.available(k)) selected = k;
        }
        int count = UltimateKind.values().length;
        for (int i=0;i<count;i++) {
            UltimateKind kind = UltimateKind.byIndex(i);
            if (kind == null) continue;
            int x=sx(i), y=sy(i);
            boolean available=UltimateClientState.available(kind);
            boolean chosen=selected==kind;
            boolean current=UltimateClientState.kind()==kind;
            int color=UltimateSelectScreen.colorOf(kind);
            int size=chosen?72:60;
            RenderSystem.enableBlend();
            if (chosen) UltimateHud.tinted(context,GLOW,x-size/2-18,y-size/2-18,size+36,color,0.72f);
            context.fill(x-size/2,y-size/2,x+size/2,y+size/2,available?0xE51A2638:0xE5090D16);
            UltimateHud.tinted(context,RING,x-size/2-3,y-size/2-3,size+6,available?color:0xFF566070,chosen?1.0f:0.55f);
            UltimateHud.tinted(context,BUBBLE,x-size/4,y-size/4,size/2,available?0xFFFFFFFF:0xFF777777,available?0.9f:0.35f);
            RenderSystem.disableBlend();
            Text name=Text.translatable("ultimate.bubblegun."+kind.id()+".name");
            int textColor=available?(chosen?0xFFFFFFFF:color):0xFF77808D;
            context.drawCenteredTextWithShadow(textRenderer,name,x,y+size/2+7,textColor);
            if (current) context.drawCenteredTextWithShadow(textRenderer,Text.translatable("ultimate.bubblegun.screen.badge"),x,y-size/2-15,0xFF8FFFEA);
            if (!available) context.drawCenteredTextWithShadow(textRenderer,Text.translatable("ultimate.bubblegun.screen.sealed"),x,y-4,0xFFFFA5A5);
        }
        context.fill(cx()-31,cy()-31,cx()+31,cy()+31,0xE9111B2A);
        RenderSystem.enableBlend();
        UltimateHud.tinted(context,RING,cx()-37,cy()-37,74,selected==null?0xFF8AA0B8:UltimateSelectScreen.colorOf(selected),0.95f);
        UltimateHud.tinted(context,BUBBLE,cx()-17,cy()-17,34,0xFFFFFFFF,0.95f);
        RenderSystem.disableBlend();

        Text title=Text.translatable("ultimate.bubblegun.screen.title");
        context.drawCenteredTextWithShadow(textRenderer,title,cx(),Math.max(8,cy()-radius()-58),0xFFFFFFFF);
        Text hint=Text.translatable("ultimate.bubblegun.screen.keys",UltimateInput.castKeyName(),UltimateInput.menuKeyName());
        context.drawCenteredTextWithShadow(textRenderer,hint,cx(),Math.min(height-16,cy()+radius()+58),0xFFB6C6D8);
        if(selected!=null){
            Text desc=Text.translatable("ultimate.bubblegun."+selected.id()+".subtitle").formatted(Formatting.BOLD);
            context.drawCenteredTextWithShadow(textRenderer,desc,cx(),cy()+44,UltimateSelectScreen.colorOf(selected));
        }
    }

    @Nullable
    private UltimateKind selectedAvailable(int index) {
        UltimateKind kind=UltimateKind.byIndex(index);
        return kind!=null && UltimateClientState.available(kind)?kind:null;
    }

    private int sectorAt(double mx,double my) {
        double dx=mx-cx(), dy=my-cy();
        if(Math.hypot(dx,dy)<radius()*0.48 || Math.hypot(dx,dy)>radius()+54) return -1;
        double a=Math.atan2(dy,dx)+Math.PI/2.0;
        double step=Math.PI*2.0/UltimateKind.values().length;
        return Math.floorMod((int)Math.round(a/step),UltimateKind.values().length);
    }

    private void move(int direction) {
        int count=UltimateKind.values().length;
        int start=selected==null?0:selected.ordinal();
        for(int n=1;n<=count;n++){
            int i=Math.floorMod(start+direction*n,count);
            UltimateKind k=selectedAvailable(i);
            if(k!=null){selected=k;return;}
        }
    }

    private void confirmChoice() {
        if(selected==null || !UltimateClientState.available(selected) || confirmed>=0) return;
        if(UltimateClientState.kind()==selected){close();return;}
        ClientPlayNetworking.send(new UltimateRequestPayload(UltimateRequestPayload.CHOOSE,selected.ordinal(),0,0,0));
        confirmed=clock;
        close();
    }

    @Override public boolean mouseClicked(double mouseX,double mouseY,int button) {
        if(button==0 && confirmed<0){
            int index=sectorAt(mouseX,mouseY);
            UltimateKind kind=selectedAvailable(index);
            if(kind!=null){selected=kind;confirmChoice();return true;}
        }
        return super.mouseClicked(mouseX,mouseY,button);
    }

    @Override public boolean keyPressed(int keyCode,int scanCode,int modifiers) {
        if(keyCode==GLFW.GLFW_KEY_LEFT || keyCode==GLFW.GLFW_KEY_UP){move(-1);return true;}
        if(keyCode==GLFW.GLFW_KEY_RIGHT || keyCode==GLFW.GLFW_KEY_DOWN){move(1);return true;}
        if(keyCode==GLFW.GLFW_KEY_ENTER || keyCode==GLFW.GLFW_KEY_KP_ENTER || keyCode==GLFW.GLFW_KEY_SPACE){confirmChoice();return true;}
        return super.keyPressed(keyCode,scanCode,modifiers);
    }

    @Override public void close() {
        if(firstTime && UltimateClientState.kind()==null && client!=null && client.player!=null){
            client.player.sendMessage(Text.translatable("ultimate.bubblegun.screen.later",UltimateInput.menuKeyName()).formatted(Formatting.GRAY),false);
        }
        super.close();
    }
}
