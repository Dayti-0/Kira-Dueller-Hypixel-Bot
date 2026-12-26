package epee17;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.common.MinecraftForge;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.util.glu.Project;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.PrintWriter;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.List;
import java.util.UUID;

/**
 * Un mod pour un vrai Minecraft 1.7.10 : il relève où et comment l'épée y est dessinée, pour que l'essai en jeu
 * de Kira puisse vérifier que l'ancienne animation est reproduite à l'identique. Voir relever.sh.
 *
 * Il n'appelle le code de Minecraft que par ses noms « SRG » : aucun outil de compilation de la 1.7.10 n'est
 * nécessaire, seulement le .jar de Forge.
 */
@Mod(modid = "epee17", name = "Epee 1.7", version = "1")
public class Reference {

    /** Chaque coup est relevé en dix étapes, du début à la fin. */
    private static final int STEPS = 10;

    private final File folder = new File("releve");
    private PrintWriter positions;
    private PrintWriter out;
    private boolean isStarted;
    private boolean isCaptured;
    private int ticks;
    private float[] matrix;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) throws Exception {
        folder.mkdirs();
        positions = new PrintWriter(new File(folder, "epee-1.7.10.txt"), "UTF-8");
        positions.println("# Où un vrai Minecraft 1.7.10 dessine l'épée. Fichier écrit par tools/epee-1.7.");
        positions.println("# Une position par ligne : vue, geste et avancée du coup en dixièmes, puis la matrice finale, colonne par colonne.");
        out = new PrintWriter(new File(folder, "releve.txt"), "UTF-8");
        MinecraftForge.EVENT_BUS.register(this);
        FMLCommonHandler.instance().bus().register(this);
    }

    // ----------------------------------------------------------------- déroulement

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        try {
            tick();
        } catch (Throwable error) {
            stop(error);
        }
    }

    private void tick() throws Exception {
        Object mc = minecraft();
        Object screen = get(mc, "field_71462_r");
        if (!isStarted) {
            if (screen == null || !screen.getClass().getSimpleName().equals("GuiMainMenu")) return;
            isStarted = true;
            startWorld(mc);
            return;
        }
        Object player = get(mc, "field_71439_g");
        if (player == null || get(mc, "field_71441_e") == null || screen != null) {
            ticks = 0;
            return;
        }
        ticks++;
        if (ticks == 20) prepareServer();
        if (ticks > 20 && ticks < 100) lookAt(player, 0f);
        if (isCaptured) punch(mc, player, ticks);
    }

    private void startWorld(Object mc) throws Exception {
        Class<?> settings = type("world.WorldSettings");
        Class<?> gameType = type("world.WorldSettings$GameType");
        Class<?> worldType = type("world.WorldType");
        Object survival = null;
        for (Object value : gameType.getEnumConstants()) if (((Enum<?>) value).name().equals("SURVIVAL")) survival = value;
        Object flat = get(worldType, "field_77138_c");
        Constructor<?> constructor = settings.getConstructor(long.class, gameType, boolean.class, boolean.class, worldType);
        Object world = constructor.newInstance(1L, survival, false, false, flat);
        call(mc, "func_71371_a", new Class<?>[]{String.class, String.class, settings}, "releve", "releve", world);
    }

    /** Midi, et une épée dans la main du joueur pour que le serveur accepte la parade. */
    private void prepareServer() throws Exception {
        Object server = call(type("server.MinecraftServer"), "func_71276_C", new Class<?>[0]);
        for (Object world : (Object[]) get(server, "field_71305_c")) {
            call(world, "func_72877_b", new Class<?>[]{long.class}, 6000L);
        }
        Object manager = call(server, "func_71203_ab", new Class<?>[0]);
        Object player = ((List<?>) get(manager, "field_72404_b")).get(0);
        hold(player, sword());
    }

    @SubscribeEvent
    public void onHand(RenderHandEvent event) {
        if (isCaptured || ticks < 100) return;
        isCaptured = true;
        try {
            capture();
        } catch (Throwable error) {
            stop(error);
        }
    }

    private void stop(Throwable error) {
        if (error instanceof InvocationTargetException) error = error.getCause();
        if (error != null) {
            out.println("ERREUR " + error);
            error.printStackTrace(out);
            error.printStackTrace();
        } else {
            out.println("TERMINE");
        }
        out.flush();
        try {
            call(minecraft(), "func_71400_g", new Class<?>[0]);
        } catch (Throwable ignored) {
            System.exit(1);
        }
    }

    // ----------------------------------------------------------------- relevé des images

    private void capture() throws Exception {
        Object mc = minecraft();
        Object player = get(mc, "field_71439_g");
        Object renderer = get(mc, "field_71460_t");
        Object hand = get(renderer, "field_78516_c");
        Object sword = sword();
        watch(call(sword, "func_77973_b", new Class<?>[0]));
        lookAt(player, 0f);

        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        Method renderHand = method(renderer.getClass(), "func_78476_b", float.class, int.class);
        for (boolean isBlocking : new boolean[]{false, true}) {
            for (int step = 0; step <= STEPS; step++) {
                hold(player, sword);
                pose(player, sword, isBlocking, step / (float) STEPS);
                set(hand, "field_78453_b", sword);
                set(hand, "field_78454_c", 1f);
                set(hand, "field_78451_d", 1f);
                clear();
                renderHand.invoke(renderer, 0f, 0);
                save("main", isBlocking, step);
            }
        }
        pose(player, null, false, 0f);

        // Un autre joueur, vu de trois quarts
        Class<?> world = type("world.World");
        Class<?> profile = Class.forName("com.mojang.authlib.GameProfile");
        Object other = type("client.entity.EntityOtherPlayerMP").getConstructor(world, profile)
            .newInstance(get(mc, "field_71441_e"), profile.getConstructor(UUID.class, String.class).newInstance(new UUID(0, 0), "Rival"));
        hold(other, sword);
        face(other, 0f);
        Object settings = get(mc, "field_71474_y");
        set(settings, "field_74319_N", true);
        for (boolean isSneaking : new boolean[]{false, true}) {
            call(other, "func_70095_a", new Class<?>[]{boolean.class}, isSneaking);
            for (boolean isBlocking : new boolean[]{false, true}) {
                for (int step = 0; step <= STEPS; step++) {
                    pose(other, sword, isBlocking, step / (float) STEPS);
                    clear();
                    drawPlayer(mc, renderer, other);
                    save(isSneaking ? "accroupi" : "joueur", isBlocking, step);
                }
            }
        }
        set(settings, "field_74319_N", false);
        GL11.glPopAttrib();
        positions.close();
    }

    /** La même vue est refaite par l'essai de Kira : ne rien y changer sans changer les deux. */
    private void drawPlayer(Object mc, Object renderer, Object player) throws Exception {
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glLoadIdentity();
        Project.gluPerspective(30f, integer(mc, "field_71443_c") / (float) integer(mc, "field_71440_d"), 0.05f, 100f);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glLoadIdentity();
        GL11.glDisable(GL11.GL_FOG);
        GL11.glColor4f(1f, 1f, 1f, 1f);
        call(type("client.renderer.RenderHelper"), "func_74519_b", new Class<?>[0]);
        GL11.glTranslatef(0f, -1f, -4.5f);
        GL11.glRotatef(35f, 0f, 1f, 0f);
        call(renderer, "func_78463_b", new Class<?>[]{double.class}, 0.0);
        Class<?> helper = type("client.renderer.OpenGlHelper");
        call(helper, "func_77475_a", new Class<?>[]{int.class, float.class, float.class}, get(helper, "field_77476_b"), 240f, 240f);
        Object manager = get(type("client.renderer.entity.RenderManager"), "field_78727_a");
        Class<?>[] types = {type("entity.Entity"), double.class, double.class, double.class, float.class, float.class};
        call(manager, "func_147940_a", types, player, 0.0, 0.0, 0.0, 0f, 0f);
        call(renderer, "func_78483_a", new Class<?>[]{double.class}, 0.0);
    }

    private void clear() {
        matrix = null;
        GL11.glClearColor(1f, 0f, 1f, 1f);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
    }

    /** Le jeu demande la largeur de l'image juste avant de dessiner l'épée : c'est là que sa position est lue. */
    private void watch(Object item) throws Exception {
        final Object icon = get(item, "field_77791_bV");
        set(item, "field_77791_bV", Proxy.newProxyInstance(
            icon.getClass().getClassLoader(), new Class<?>[]{type("util.IIcon")}, new InvocationHandler() {
                @Override
                public Object invoke(Object proxy, Method method, Object[] arguments) throws Throwable {
                    if (method.getName().equals("func_94211_a")) {
                        FloatBuffer buffer = BufferUtils.createFloatBuffer(16);
                        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, buffer);
                        matrix = new float[16];
                        buffer.get(matrix);
                    }
                    return method.invoke(icon, arguments);
                }
            }
        ));
    }

    private void save(String view, boolean isBlocking, int step) throws Exception {
        String name = view + "-" + (isBlocking ? "parade" : "repos") + "-" + step;
        if (matrix == null) throw new IllegalStateException(name + " : aucune épée dessinée");
        StringBuilder line = new StringBuilder(name);
        for (float value : matrix) line.append(' ').append(value);
        positions.println(line);

        Object mc = minecraft();
        int width = integer(mc, "field_71443_c");
        int height = integer(mc, "field_71440_d");
        IntBuffer buffer = BufferUtils.createIntBuffer(width * height);
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 4);
        GL11.glReadPixels(0, 0, width, height, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, buffer);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        int[] pixels = new int[width];
        for (int row = 0; row < height; row++) {
            buffer.position((height - 1 - row) * width);
            buffer.get(pixels);
            image.setRGB(0, row, width, 1, pixels, 0, width);
        }
        ImageIO.write(image, "png", new File(folder, name + ".png"));
    }

    // ----------------------------------------------------------------- parade et clic gauche tenus face au sol

    private static final int PUNCH_AT = 140;

    private void punch(Object mc, Object player, int tick) throws Exception {
        Object settings = get(mc, "field_71474_y");
        int use = (Integer) call(get(settings, "field_74313_G"), "func_151463_i", new Class<?>[0]);
        int attack = (Integer) call(get(settings, "field_74312_F"), "func_151463_i", new Class<?>[0]);
        if (tick < PUNCH_AT) {
            lookAt(player, 90f);
            return;
        }
        if (tick == PUNCH_AT) press(use, true);
        if (tick == PUNCH_AT + 5) press(attack, true);
        out.println("TICK " + (tick - PUNCH_AT) + " pare=" + (integer(player, "field_71072_f") > 0)
            + " geste=" + get(player, "field_82175_bq") + " " + get(player, "field_110158_av") + " " + get(player, "field_70733_aJ")
            + " ecran=" + get(mc, "field_71415_G"));
        if (tick == PUNCH_AT + 30) press(attack, false);
        if (tick == PUNCH_AT + 40) press(use, false);
        if (tick == PUNCH_AT + 45) stop(null);
    }

    private void press(int key, boolean isDown) throws Exception {
        call(type("client.settings.KeyBinding"), "func_74510_a", new Class<?>[]{int.class, boolean.class}, key, isDown);
    }

    // ----------------------------------------------------------------- joueur

    private Object sword() throws Exception {
        Class<?> item = type("item.Item");
        Object diamondSword = get(type("init.Items"), "field_151048_u");
        return type("item.ItemStack").getConstructor(item).newInstance(diamondSword);
    }

    private void hold(Object player, Object sword) throws Exception {
        Object inventory = get(player, "field_71071_by");
        ((Object[]) get(inventory, "field_70462_a"))[integer(inventory, "field_70461_c")] = sword;
    }

    private void pose(Object player, Object sword, boolean isBlocking, float swing) throws Exception {
        set(player, "field_71074_e", isBlocking ? sword : null);
        set(player, "field_71072_f", isBlocking ? 71990 : 0);
        set(player, "field_70733_aJ", swing);
        set(player, "field_70732_aI", swing);
        // Le balancement des bras au repos dépend de l'âge du joueur
        set(player, "field_70173_aa", 0);
    }

    /** Tout le corps vers le sud. */
    private void face(Object player, float pitch) throws Exception {
        for (String yaw : new String[]{"field_70177_z", "field_70126_B", "field_70761_aq", "field_70760_ar", "field_70759_as", "field_70758_at"}) {
            set(player, yaw, 0f);
        }
        for (String name : new String[]{"field_70125_A", "field_70127_C"}) set(player, name, pitch);
    }

    /** La main suit le regard avec un peu de retard : ici, elle l'a deja rattrape. */
    private void lookAt(Object player, float pitch) throws Exception {
        face(player, pitch);
        for (String yaw : new String[]{"field_71154_f", "field_71163_h"}) set(player, yaw, 0f);
        for (String name : new String[]{"field_71155_g", "field_71164_i"}) set(player, name, pitch);
    }

    // ----------------------------------------------------------------- accès au code du jeu

    private static Object minecraft() throws Exception {
        return call(type("client.Minecraft"), "func_71410_x", new Class<?>[0]);
    }

    private static Class<?> type(String name) throws ClassNotFoundException {
        return Class.forName("net.minecraft." + name);
    }

    private static Class<?> typeOf(Object owner) {
        return owner instanceof Class<?> ? (Class<?>) owner : owner.getClass();
    }

    private static Field field(Object owner, String name) throws NoSuchFieldException {
        for (Class<?> type = typeOf(owner); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                // Plus haut, peut-être
            }
        }
        throw new NoSuchFieldException(typeOf(owner) + "." + name);
    }

    private static Method method(Class<?> owner, String name, Class<?>... types) throws NoSuchMethodException {
        for (Class<?> type = owner; type != null; type = type.getSuperclass()) {
            try {
                Method method = type.getDeclaredMethod(name, types);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException ignored) {
                // Plus haut, peut-être
            }
        }
        throw new NoSuchMethodException(owner + "." + name);
    }

    private static Object get(Object owner, String name) throws Exception {
        return field(owner, name).get(owner instanceof Class<?> ? null : owner);
    }

    private static int integer(Object owner, String name) throws Exception {
        return (Integer) get(owner, name);
    }

    private static void set(Object owner, String name, Object value) throws Exception {
        field(owner, name).set(owner instanceof Class<?> ? null : owner, value);
    }

    private static Object call(Object owner, String name, Class<?>[] types, Object... arguments) throws Exception {
        return method(typeOf(owner), name, types).invoke(owner instanceof Class<?> ? null : owner, arguments);
    }
}
