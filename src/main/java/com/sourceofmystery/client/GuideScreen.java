package com.sourceofmystery.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.systems.RenderSystem;
import com.sourceofmystery.SourceOfMystery;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraftforge.registries.ForgeRegistries;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Minimal reader for this mod's own shared guide resources. No external book library needed. */
public final class GuideScreen extends Screen {
    private static final int W = 412, H = 254, LEFT = 23, RIGHT = 225, COL = 164;
    private static final int INK = 0xff382534, WINE = 0xff732d43, MUTED = 0xff79503a, GOLD = 0xffbd8c50;
    private static final String ROOT = "patchouli_books/guide/";
    private record Entry(String name, String category, int order, List<JsonObject> pages) {}
    private record Link(int x, int y, int w, int h, int destination) {
        boolean contains(double u, double v) { return u >= x && v >= y && u < x+w && v < y+h; }
    }

    private final List<Entry> entries = new ArrayList<>();
    private final List<Link> links = new ArrayList<>();
    private final String[] categories = new String[3];
    private int entry = -1, page;
    private float scale, ox, oy;
    private double u, v;
    private ItemStack hovered = ItemStack.EMPTY;

    private GuideScreen() { super(Component.translatable("item.sourceofmystery.guide_book")); }

    public static void open() { Minecraft.getInstance().setScreen(new GuideScreen()); }

    @Override protected void init() {
        scale = Math.min(1.5f, Math.min((width - 8f) / W, (height - 8f) / H));
        // Keep glyphs aligned to screen pixels at common GUI scales.
        if (scale >= 1 && scale < 1.5f) scale = 1;
        ox = Math.round((width - W * scale) / 2);
        oy = Math.round((height - H * scale) / 2);
        if (!entries.isEmpty()) return;
        var resources = minecraft.getResourceManager();
        String lang = minecraft.getLanguageManager().getSelected().equals("zh_cn") ? "zh_cn" : "en_us";
        String[] sections = {"basics", "equipment", "boss"};
        for (int i = 0; i < sections.length; i++) {
            String prefix = ROOT + lang + "/";
            var category = read(ResourceLocation.fromNamespaceAndPath(SourceOfMystery.MOD_ID,
                    prefix + "categories/" + sections[i] + ".json"));
            categories[i] = GsonHelper.getAsString(category, "name", sections[i]);
            var files = resources.listResources(prefix + "entries/" + sections[i],
                    id -> id.getNamespace().equals(SourceOfMystery.MOD_ID) && id.getPath().endsWith(".json"));
            List<Entry> group = new ArrayList<>();
            for (var id : files.keySet()) {
                var data = read(id);
                if (!data.has("pages")) continue;
                List<JsonObject> pages = new ArrayList<>();
                for (var element : data.getAsJsonArray("pages")) if (element.isJsonObject()) pages.add(element.getAsJsonObject());
                if (!pages.isEmpty()) group.add(new Entry(GsonHelper.getAsString(data, "name", ""),
                        categories[i], GsonHelper.getAsInt(data, "sortnum", 0), pages));
            }
            group.sort(Comparator.comparingInt(Entry::order));
            entries.addAll(group);
        }
    }

    private JsonObject read(ResourceLocation id) {
        try (var reader = minecraft.getResourceManager().openAsReader(id)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException | RuntimeException error) {
            SourceOfMystery.LOGGER.warn("Unable to read guide page {}", id, error);
            return new JsonObject();
        }
    }

    private void center(GuiGraphics g, String s, int x, int y, int color) {
        g.drawString(font, s, x - font.width(s)/2, y, color, false);
    }

    private void heading(GuiGraphics g, int x, int y, String name) {
        int gap = (COL - font.width(name))/2 - 7;
        if (gap > 0) {
            g.fill(x, y+4, x+gap, y+5, GOLD);
            g.fill(x+COL-gap, y+4, x+COL, y+5, GOLD);
        }
        center(g, name, x+COL/2, y, WINE);
    }

    private void paper(GuiGraphics g) {
        g.fill(1, 6, W+2, H+4, 0x65000000);
        g.fill(0, 0, W, H, 0xff301e37);
        g.renderOutline(3, 3, W-6, H-6, GOLD);
        for (int x : new int[]{8, W/2+1}) {
            g.fill(x, 10, x+197, H-7, 0xffae8052);
            g.fillGradient(x, 7, x+197, H-10, 0xfffff3d7, 0xffedd4a6);
            g.renderOutline(x+4, 11, 189, H-25, 0x60895a31);
            for (int dx : new int[]{3, 189}) for (int y : new int[]{10, H-18})
                g.fill(x+dx, y, x+dx+5, y+5, 0xffa67741);
        }
        for (int i=0; i<12; i++) {
            int shade = ((12-i)*8 << 24) | 0x633a2a;
            g.fill(204-i, 7, 205-i, H-10, shade);
            g.fill(207+i, 7, 208+i, H-10, shade);
        }
        g.fill(205, 7, 207, H-10, 0xff816143);
        g.fill(391, 0, 399, 31, 0xff79273a);
        g.fill(394, 0, 396, 28, GOLD);
    }

    private void art(GuiGraphics g, JsonObject pageData, int x, int y, int size) {
        var id = ResourceLocation.tryParse(pageData.getAsJsonArray("images").get(0).getAsString());
        if (id == null) return;
        RenderSystem.enableBlend();
        g.blit(id, x, y, size, size, 0, 0, 200, 200, 256, 256);
        RenderSystem.disableBlend();
    }

    private void index(GuiGraphics g) {
        heading(g, LEFT, 24, "§l" + title.getString());
        heading(g, RIGHT, 24, "§l" + categories[2]);
        String letter = Component.translatable("book.sourceofmystery.guide.landing").getString();
        int left = 42, right = 43;
        for (var line : font.split(Component.literal(letter.replace("$(br2)", "\n")), COL)) {
            g.drawString(font, line, LEFT + 1, left, MUTED, false);
            left += 11;
        }
        left += 6;
        String previous = "";
        for (int i = 0; i < entries.size(); i++) {
            var topic = entries.get(i);
            boolean illustrated = topic.category().equals(categories[2]);
            if (!illustrated && !previous.equals(topic.category())) {
                g.drawString(font, topic.category(), LEFT+2, left, MUTED, false);
                left += 12;
            }
            previous = topic.category();
            int x = illustrated ? RIGHT : LEFT, y = illustrated ? right : left, h = illustrated ? 26 : 16;
            var link = new Link(x,y,COL,h,i);
            links.add(link);
            if (link.contains(u,v)) g.fill(x,y,x+COL,y+h,0x28a43d2f);
            var first = topic.pages().get(0);
            if (first.has("images")) art(g,first,x+2,y+1,24);
            else center(g, "0"+(topic.order()+1),x+12,y+4,MUTED);
            g.drawString(font,topic.name(),x+31,y+(h-8)/2,link.contains(u,v)?WINE:INK,false);
            g.fill(x+30,y+h-1,x+COL,y+h,0x40835a3a);
            if (illustrated) right+=h; else left+=h+1;
        }
    }

    private static String plain(String s) {
        // Keep Chinese quantities and units together in Minecraft's space-based line wrapper.
        s = s.replaceAll("(?<=[0-9%]) (?=\\p{IsHan})", "\u00a0");
        return s.replace("%%","%").replace("$(br2)","\n\n").replace("$(br)","\n").replace("$(li)","\n• ")
                .replace("$(l)","§l").replace("$(item)","§4").replace("$()","§r");
    }

    private void icon(GuiGraphics g, ItemStack stack, int x, int y) {
        g.fill(x-1,y-1,x+17,y+17,0x26856046);
        g.renderItem(stack,x,y);
        if (u>=x && u<x+16 && v>=y && v<y+16) hovered=stack;
    }

    private int recipe(GuiGraphics g, int x, int y, String key) {
        var id = ResourceLocation.tryParse(key);
        if (id == null || minecraft.level == null) return y;
        var recipe = minecraft.level.getRecipeManager().byKey(id).orElse(null);
        if (recipe == null) return y;
        var ingredients = recipe.getIngredients();
        int cols = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : Math.min(3, Math.max(1,ingredients.size()));
        int rows = (ingredients.size()+cols-1)/cols;
        int sx=x+(COL-cols*19-50)/2;
        for (int i=0;i<ingredients.size();i++) {
            var choices=ingredients.get(i).getItems();
            if (choices.length>0) icon(g, choices[0], sx+i%cols*19, y+i/cols*19);
        }
        int mid=y+(rows-1)*19/2;
        center(g, "→", sx+cols*19+13,mid+4,MUTED);
        icon(g,recipe.getResultItem(minecraft.level.registryAccess()),sx+cols*19+33,mid);
        return y+rows*19+9;
    }

    private void leaf(GuiGraphics g, int x, int number) {
        Entry topic = entries.get(entry);
        if (number >= topic.pages().size()) return;
        JsonObject data = topic.pages().get(number);
        String name = GsonHelper.getAsString(data, "title", x == LEFT ? topic.name() : topic.category());
        heading(g,x,24,name);
        int y = 45;
        String text = plain(GsonHelper.getAsString(data,"text",""));
        if (data.has("images")) {
            art(g,data,x+4,42,156);
            center(g,text,x+COL/2,206,WINE);
            return;
        }
        if (data.has("item")) {
            var id = ResourceLocation.tryParse(data.get("item").getAsString());
            var item = id == null ? null : ForgeRegistries.ITEMS.getValue(id);
            if (item != null) {
                var stack = new ItemStack(item);
                icon(g,stack,x+2,y);
                g.drawString(font,stack.getHoverName().getString(),x+25,y+4,WINE,false);
                y+=25;
            }
        }
        if (data.has("recipe")) y=recipe(g,x,y,data.get("recipe").getAsString());
        var lines = font.split(Component.literal(text),COL);
        int spacing = Math.min(13, (218-y)/Math.max(1,lines.size()));
        for (var line : lines) {
            g.drawString(font,line,x,y,INK,false);
            y+=spacing;
        }
    }

    private void nav(GuiGraphics g, int x, String label, int dest) {
        var link = new Link(x-38,219,76,20,dest);
        links.add(link);
        center(g,label,x,225,link.contains(u,v) ? WINE : MUTED);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partialTick) {
        renderBackground(g);
        links.clear();
        hovered = ItemStack.EMPTY;
        u=(mx-ox)/scale;
        v=(my-oy)/scale;
        g.pose().pushPose();
        g.pose().translate(ox,oy,0);
        g.pose().scale(scale,scale,1);
        paper(g);
        if (entry<0) index(g);
        else {
            leaf(g, LEFT, page);
            leaf(g, RIGHT, page+1);
            nav(g,67,"‹  "+Component.translatable("guide.sourceofmystery.previous").getString(),-2);
            nav(g,345,Component.translatable("guide.sourceofmystery.next").getString()+"  ›",-3);
            nav(g,150, "§l"+Component.translatable("guide.sourceofmystery.contents").getString(),-1);
            center(g, (page/2+1)+" / "+((entries.get(entry).pages().size()+1)/2), RIGHT+34,225,MUTED);
        }
        g.pose().popPose();
        if (!hovered.isEmpty()) g.renderTooltip(font,hovered,mx,my);
        super.render(g,mx,my,partialTick);
    }

    private void turn(int dest) {
        if (entries.isEmpty()) return;
        if (dest == -3) {
            if (entry >= 0 && page+2<entries.get(entry).pages().size()) page+=2;
            else { entry=entry+1<entries.size()?entry+1:-1; page=0; }
        } else if (dest == -2) {
            if (page>0) page-=2;
            else {
                entry=entry<0?entries.size()-1:entry-1;
                page=entry<0?0:(entries.get(entry).pages().size()-1)/2*2;
            }
        } else { entry=dest; page=0; }
        minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                net.minecraft.sounds.SoundEvents.BOOK_PAGE_TURN,1.0f));
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (button==1 && entry>=0) { turn(-1); return true; }
        if (button==0) for (var link:links) if (link.contains((x-ox)/scale,(y-oy)/scale)) {
            turn(link.destination());
            return true;
        }
        return super.mouseClicked(x,y,button);
    }

    @Override public boolean mouseScrolled(double x, double y, double delta) {
        if (delta != 0) turn(delta>0?-2:-3);
        return true;
    }

    @Override public boolean keyPressed(int key,int scan,int mods) {
        if (key==GLFW.GLFW_KEY_RIGHT || key==GLFW.GLFW_KEY_PAGE_DOWN) turn(-3);
        else if (key==GLFW.GLFW_KEY_LEFT || key==GLFW.GLFW_KEY_PAGE_UP) turn(-2);
        else if (key==GLFW.GLFW_KEY_HOME || key==GLFW.GLFW_KEY_BACKSPACE) turn(-1);
        else return super.keyPressed(key,scan,mods);
        return true;
    }
}
