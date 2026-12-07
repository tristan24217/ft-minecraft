package ftminecraft.client;

import ftminecraft.client.audio.Acoustics;
import ftminecraft.client.audio.EntitySounds;
import ftminecraft.client.audio.MusicPlayer;
import ftminecraft.client.audio.PlayerSounds;
import ftminecraft.client.audio.SoundMaterial;
import ftminecraft.client.audio.SoundSystem;
import ftminecraft.client.render.AmbientOcclusion;
import ftminecraft.client.render.CloudRenderer;
import ftminecraft.client.render.ItemRenderer;
import ftminecraft.client.render.OverlayRenderer;
import ftminecraft.client.render.PlayerRenderer;
import ftminecraft.client.render.SceneTarget;
import ftminecraft.client.render.ShadowMap;
import ftminecraft.client.render.SkyRenderer;
import ftminecraft.client.render.TextRenderer;
import ftminecraft.client.render.WorldRenderer;
import ftminecraft.engine.Input;
import ftminecraft.engine.Window;
import ftminecraft.entity.Inventory;
import ftminecraft.entity.Player;
import ftminecraft.entity.PlayerSave;
import ftminecraft.net.Connection;
import ftminecraft.net.LocalConnection;
import ftminecraft.net.Message;
import ftminecraft.net.MessageCodec;
import ftminecraft.net.TcpConnection;
import ftminecraft.server.Server;
import ftminecraft.world.Block;
import ftminecraft.world.Chunk;
import ftminecraft.world.Raycast;
import ftminecraft.world.World;
import ftminecraft.world.WorldEdits;
import ftminecraft.world.gen.Biome;
import ftminecraft.world.gen.TerrainGenerator;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.Version;
import org.lwjgl.system.MemoryUtil;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Path;
import java.nio.ByteBuffer;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL20.GL_SHADING_LANGUAGE_VERSION;

/** Boucle principale du client. */
public final class Game {

    private static final String TITLE = "ft_minecraft";

    private static final float MOUSE_SENSITIVITY = 0.0022f;
    private static final float KEY_LOOK_SPEED = (float) Math.toRadians(100);

    // Le champ de vision s'élargit pendant le sprint.
    private static final float BASE_FOV = 70f;
    private static final float SPRINT_FOV = 80f;

    private static final double REACH = 5.0; // portée du bras
    private static final double ACTION_INTERVAL = 0.22;
    private static final double ATTACK_INTERVAL = 0.5;
    private static final double ZOMBIE_HEIGHT = 1.8;
    private static final double HURT_FLASH_TIME = 0.4;
    private static final double SNAPSHOT_INTERVAL = 10.0;
    private static final double MOVE_INTERVAL = 1.0 / Server.TICKS_PER_SECOND;
    // Au bout de 30 secondes sans réponse, le client est retiré.
    private static final double SERVER_TIMEOUT_SECONDS = 30;

    /** Distance de rendu en blocs. */
    private static final int RENDER_DISTANCE = 260;

    // Brouillard dans l'eau.
    private static final Vector3f WATER_FOG_COLOR = new Vector3f(0.09f, 0.24f, 0.50f);
    private static final float WATER_FOG_START = 0f;
    private static final float WATER_FOG_END = 28f;

    /** Options de lancement. */
    public record Options(long maxFrames, boolean screenshotAtEnd, double startX, double startY, double startZ,
                          double autoFlySpeed, long seed, float startYaw, float startPitch, boolean positionGiven,
                          double startHour, String name, int hostPort, String connectHost, int connectPort,
                          boolean windowed) {}

    private final Options options;

    private Window window;
    private Input input;
    private WorldRenderer worldRenderer;
    private OverlayRenderer overlay;
    private SkyRenderer skyRenderer;
    private ShadowMap shadowMap;
    private boolean shadowsEnabled = true;
    private SceneTarget scene;
    private AmbientOcclusion ambientOcclusion;
    private CloudRenderer clouds;
    private boolean ambientOcclusionEnabled = true;
    private final DayCycle day;
    private final Vector3f fogColor = new Vector3f();
    private ItemRenderer itemRenderer;
    private ChunkStreamer streamer;
    private TerrainGenerator generator;
    private WorldEdits edits;
    private Server localServer;
    private Connection connection;
    private double snapshotTimer;
    private double moveTimer;
    private boolean fastTimeRequested;
    private double timeSpeed = 1;
    private final World world = new World();
    private final Camera camera = new Camera();
    private final Player player = new Player();
    private final Player.Controls controls = new Player.Controls();
    private final Inventory inventory = new Inventory();
    private final ClientItems items = new ClientItems(); // objets au sol, gérés par le serveur
    private int myId;
    private boolean inventoryChanged;
    private final Map<Integer, RemotePlayer> remotePlayers = new LinkedHashMap<>();
    private final Map<Integer, RemotePlayer> mobs = new LinkedHashMap<>();
    private PlayerRenderer playerRenderer;
    private final Vector4f projected = new Vector4f();

    // Bloc visé au centre de l'écran, s'il y en a un à portée.
    private final Raycast.Hit target = new Raycast.Hit();
    private final Vector3d lookDirection = new Vector3d();
    private boolean hasTarget;
    private double breakTimer;
    private double placeTimer;
    private boolean ignoreClick;
    private int nextBiome;

    private float fov = BASE_FOV;
    private boolean screenshotRequested;
    private double lastFps;
    private double lastFrameMs;
    private TextRenderer text;
    private boolean debugVisible;
    private Hud hud;
    private boolean hudVisible = true;
    private String disconnectReason;
    private final Chat chat = new Chat();
    private final FirstPersonHand hand = new FirstPersonHand();
    private SoundSystem sound;
    private PlayerSounds playerSounds; // Nos sons
    private EntitySounds entitySounds; // Ceux des autres
    private MusicPlayer music;
    private InventoryScreen inventoryScreen;
    private final Acoustics acoustics = new Acoustics();
    private final Matrix4f viewRotation = new Matrix4f();
    private final Vector3f lightInView = new Vector3f();
    private int health = Player.MAX_HEALTH;
    private boolean dead;
    private double hurtFlash;
    private String gpuName = "?";
    private String gpuVendor = "?";
    private String glVersion = "?";

    public Game(Options options) {
        this.options = options;
        this.day = new DayCycle(options.startHour() / 24);
    }

    public void run() {
        init();

        long frames = 0;
        double last = glfwGetTime();
        double statTimer = 0;
        int statFrames = 0;

        while (!window.shouldClose()) {
            double now = glfwGetTime();
            float dt = (float) Math.min(now - last, 0.1);
            statTimer += now - last;
            last = now;

            boolean lastFrame = options.maxFrames() > 0 && frames + 1 >= options.maxFrames();
            if (lastFrame && options.screenshotAtEnd()) {
                screenshotRequested = true;
            }

            window.pollEvents();
            update(dt);
            streamer.update(camera.position.x, camera.position.z);
            if (!window.isMinimized()) {
                render();
                if (screenshotRequested) {
                    saveScreenshot();
                    screenshotRequested = false;
                }
            }
            input.endFrame();
            window.swapBuffers();

            statFrames++;
            if (statTimer >= 0.5) {
                lastFps = statFrames / statTimer;
                lastFrameMs = 1000.0 * statTimer / statFrames;
                updateTitle();
                statTimer = 0;
                statFrames = 0;
            }

            frames++;
            if (lastFrame) {
                System.out.println(statsLine());
                window.requestClose();
            }
        }
    }

    private void init() {
        window = new Window(TITLE, 1920, 1080);
        if (window.isShrunk() && !options.windowed()) {
            // Écran de 1080p ou moins : une fenêtre n'y atteindrait pas le 1080p demandé par le sujet. On
            // démarre en plein écran, à la définition de l'écran (F11 revient en fenêtre).
            window.toggleFullscreen();
        }
        input = new Input(window.handle());
        logEnvironment();

        glEnable(GL_DEPTH_TEST);
        glEnable(GL_CULL_FACE);
        glCullFace(GL_BACK);
        glFrontFace(GL_CCW);

        worldRenderer = new WorldRenderer();
        overlay = new OverlayRenderer();
        skyRenderer = new SkyRenderer();
        shadowMap = new ShadowMap();
        scene = new SceneTarget();
        text = new TextRenderer();
        ambientOcclusion = new AmbientOcclusion();
        itemRenderer = new ItemRenderer();
        playerRenderer = new PlayerRenderer();
        hud = new Hud(text, itemRenderer, worldRenderer);
        inventoryScreen = new InventoryScreen(text, itemRenderer, worldRenderer, this::tossFromScreen);
        sound = new SoundSystem();
        playerSounds = new PlayerSounds(sound);
        entitySounds = new EntitySounds(sound);
        connectToServer();
        connection.send(new Message.Hello(MessageCodec.PROTOCOL_VERSION, options.name()));
        Message.Welcome welcome = waitForWelcome();

        myId = welcome.playerId();
        generator = new TerrainGenerator(welcome.seed());
        System.out.println("[ft_minecraft] Graine   : " + generator.seed());
        music = new MusicPlayer(sound, this::musicSituation);
        clouds = new CloudRenderer(generator.seed());
        edits = new WorldEdits(null);
        streamer = new ChunkStreamer(world, generator, edits, worldRenderer, RENDER_DISTANCE);
        day.setTime(welcome.time());

        PlayerSave.State saved = welcome.saved();
        if (welcome.inventory() != null) {
            inventory.fromBytes(welcome.inventory()); // l'inventaire est toujours repris
        }
        if (saved != null && !options.positionGiven()) {
            // Reprise de la partie précédente. Tant que le chunk n'est pas chargé, le joueur attend sur place.
            player.teleport(saved.x(), saved.y(), saved.z());
            player.setFlying(saved.flying());
            player.setNoclip(saved.noclip());
            camera.rotate(saved.yaw(), saved.pitch());
            System.out.printf(Locale.ROOT, "[ft_minecraft] Reprise en %.1f %.1f %.1f avec %d bloc(s) dans l'inventaire%n",
                    saved.x(), saved.y(), saved.z(), inventory.totalCount());
        } else {
            placePlayerOnGround(options.startX(), options.startZ());
            if (!Double.isNaN(options.startY())) {
                player.position.y = options.startY();
            }
            if (options.autoFlySpeed() > 0) {
                player.setFlying(true);
                player.setNoclip(true);
                player.position.y += 13;
            }
            camera.rotate((float) Math.toRadians(options.startYaw()), (float) Math.toRadians(options.startPitch()));
        }
        followPlayer();
        sendMove();

        System.out.println("[ft_minecraft] Commandes : ZQSD déplacer | Espace sauter/nager | Ctrl sprint"
                + " | clic gauche casser | clic droit poser | 1 à 9 ou molette = choisir le bloc en main"
                + " | A (Q en QWERTY) jeter le bloc en main | E inventaire | T maintenu = accélérer le temps | O ombres | K occlusion ambiante"
                + " | F vol (Espace/Maj monter/descendre) | B turbo x10 en vol (test)"
                + " | N traverser les blocs en vol (test) | G = aller au biome suivant (test)"
                + " | premier clic = capturer la souris | flèches = regarder"
                + " | Entrée = chat | Échap = libérer la souris puis quitter"
                + " | V vsync | F1 masquer l'interface | F2 capture d'écran | F3 écran de debug | F11 plein écran | Tab liste des joueurs");
    }

    /**
     * Rejoint la partie d'un autre ou lance son propre serveur dans le même programme
     */
    private void connectToServer() {
        if (options.connectHost() != null) {
            System.out.println("[ft_minecraft] Connexion à " + options.connectHost() + ":" + options.connectPort() + "...");
            try {
                connection = TcpConnection.connect(options.connectHost(), options.connectPort());
            } catch (java.io.IOException e) {
                throw new ConnectionFailedException("Impossible de rejoindre " + options.connectHost() + ":"
                        + options.connectPort() + " (" + e.getMessage() + "). Le serveur est-il lancé, "
                        + "et le pare-feu le laisse-t-il passer ?");
            }
            return;
        }
        localServer = new Server(options.seed(), Path.of("saves", "seed_" + options.seed()), options.startHour() / 24);
        localServer.start();
        if (options.hostPort() != 0) {
            try {
                localServer.listen(options.hostPort());
            } catch (java.io.IOException e) {
                System.err.println("[ft_minecraft] Impossible d'accueillir des joueurs sur le port "
                        + options.hostPort() + " : " + e.getMessage());
            }
        }
        LocalConnection[] link = LocalConnection.pair();
        connection = link[0];
        localServer.accept(link[1]);
    }

    /** Attend la réponse du serveur à Hello. */
    private Message.Welcome waitForWelcome() {
        long deadline = System.nanoTime() + 10_000_000_000L;
        while (System.nanoTime() < deadline) {
            Message message = connection.poll();
            if (message instanceof Message.Welcome welcome) {
                return welcome;
            }
            if (message instanceof Message.Disconnect disconnect) {
                throw new ConnectionFailedException("Refusé par le serveur : " + disconnect.reason());
            }
            if (message == null && !connection.isOpen()) {
                throw new ConnectionFailedException("Le serveur a fermé la connexion");
            }
            if (message == null) {
                try {
                    Thread.sleep(1);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        throw new ConnectionFailedException("Le serveur n'a pas répondu");
    }

    /** Traite tout ce que le serveur a envoyé depuis la dernière image. */
    private void receiveMessages() {
        Message message;
        while ((message = connection.poll()) != null) {
            if (message instanceof Message.BlockChanged changed) {
                Block block = Block.byId(changed.block());
                Block old = Block.byId(world.blockId(changed.x(), changed.y(), changed.z()));
                edits.record(changed.x(), changed.y(), changed.z(), block);
                if (world.setBlock(changed.x(), changed.y(), changed.z(), block)) {
                    streamer.blockChanged(changed.x(), changed.z());
                    entitySounds.blockChanged(old, block, changed.x(), changed.y(), changed.z());
                }
            } else if (message instanceof Message.ChunkEdits chunkEdits) {
                applyChunkEdits(chunkEdits);
            } else if (message instanceof Message.TimeSync sync) {
                day.setTime(sync.time());
                timeSpeed = sync.speed();
            } else if (message instanceof Message.PlayerJoined joined) {
                remotePlayers.put(joined.id(), new RemotePlayer(joined.id(), joined.name(), joined.x(), joined.y(),
                        joined.z(), joined.yaw(), joined.pitch()));
                System.out.println("[ft_minecraft] " + joined.name() + " est là");
            } else if (message instanceof Message.PlayerUpdate update) {
                RemotePlayer other = remotePlayers.get(update.id());
                if (other != null) {
                    other.moveTo(update.x(), update.y(), update.z(), update.yaw(), update.pitch());
                }
            } else if (message instanceof Message.PlayerLeft left) {
                RemotePlayer other = remotePlayers.remove(left.id());
                if (other != null) {
                    System.out.println("[ft_minecraft] " + other.name + " est parti");
                }
            } else if (message instanceof Message.ItemSpawned spawned) {
                items.spawned(spawned.id(), Block.byId(spawned.block()), spawned.count(),
                        spawned.x(), spawned.y(), spawned.z());
            } else if (message instanceof Message.ItemMoved moved) {
                items.moved(moved.id(), moved.x(), moved.y(), moved.z());
            } else if (message instanceof Message.ItemRemoved removed) {
                items.removed(removed.id());
            } else if (message instanceof Message.ItemCount count) {
                items.countChanged(count.id(), count.count());
            } else if (message instanceof Message.ItemCollected collected) {
                items.collected(collected.id(), collected.playerId());
                if (collected.playerId() == myId) {
                    pickUp(Block.byId(collected.block()), collected.count());
                }
            } else if (message instanceof Message.MobSpawned spawned) {
                mobs.put(spawned.id(), new RemotePlayer(spawned.id(), "zombie", spawned.x(), spawned.y(),
                        spawned.z(), spawned.yaw(), spawned.pitch()));
            } else if (message instanceof Message.MobMoved moved) {
                RemotePlayer mob = mobs.get(moved.id());
                if (mob != null) {
                    mob.moveTo(moved.x(), moved.y(), moved.z(), moved.yaw(), moved.pitch());
                }
            } else if (message instanceof Message.MobRemoved removed) {
                mobs.remove(removed.id());
            } else if (message instanceof Message.EntityEvent event) {
                RemotePlayer who = event.mob() ? mobs.get(event.id()) : remotePlayers.get(event.id());
                if (who != null) {
                    switch (event.event()) {
                        case Message.EntityEvent.HURT, Message.EntityEvent.PUNCHED -> {
                            entitySounds.hurt(who, event.mob(), event.event() == Message.EntityEvent.PUNCHED);
                            who.hurt();
                        }
                        case Message.EntityEvent.SWING -> who.swingArm();
                        case Message.EntityEvent.DIED -> {
                            entitySounds.died(who, event.mob());
                            who.die();
                        }
                        case Message.EntityEvent.BURNING -> who.burning = true;
                        default -> { }
                    }
                }
            } else if (message instanceof Message.PlayerHealth life) {
                if (life.health() < health) {
                    hurtFlash = HURT_FLASH_TIME;
                    sound.playLocal("player_damage", 1.0f);
                    sound.playLocal("default_punch", 0.8f);
                    player.knockback(life.knockX(), life.knockY(), life.knockZ());
                }
                health = life.health();
                if (health == 0 && !dead) {
                    dead = true;
                    System.out.println("[ft_minecraft] Vous êtes mort");
                    chat.close(input);
                    closeInventory();
                    inventory.clear();
                    input.setCaptured(false);
                }
            } else if (message instanceof Message.Chat line) {
                chat.add(line.from(), line.text(), glfwGetTime());
            } else if (message instanceof Message.Disconnect disconnect) {
                lostConnection(disconnect.reason());
            }
        }
        if (disconnectReason == null) {
            if (!connection.isOpen()) {
                lostConnection("La connexion au serveur a été coupée");
            } else if (connection.silentSeconds() > SERVER_TIMEOUT_SECONDS) {
                connection.abort();
                lostConnection("Le serveur ne répond plus");
            }
        }
    }

    private void lostConnection(String reason) {
        if (disconnectReason != null) {
            return;
        }
        disconnectReason = reason;
        System.out.println("[ft_minecraft] Déconnecté : " + reason);
        chat.close(input);
        input.setCaptured(false);
    }

    /** Modifications d'un chunk reçues du serveur. */
    private void applyChunkEdits(Message.ChunkEdits message) {
        edits.putChunk(message.cx(), message.cz(), message.indices(), message.blocks());
        Chunk chunk = world.chunk(message.cx(), message.cz());
        if (chunk != null) {
            for (int i = 0; i < message.indices().length; i++) {
                chunk.setByIndex(message.indices()[i], Block.byId(message.blocks()[i]));
            }
            streamer.chunkChanged(message.cx(), message.cz());
        }
    }

    /** Le serveur valide la prise d'un objet. */
    private void pickUp(Block block, int count) {
        int added = inventory.add(block, count);
        if (added > 0) {
            inventoryChanged = true;
        }
        if (added < count) {
            connection.send(new Message.TossItem(block.id(), count - added, player.position.x,
                    player.position.y + 0.5, player.position.z, 0, 1, 0));
        }
    }

    private void sendMove() {
        connection.send(new Message.PlayerMove(player.position.x, player.position.y, player.position.z,
                camera.yaw(), camera.pitch()));
    }

    private void sendSnapshot() {
        Inventory sent = inventory;
        if (inventoryScreen.isCarrying()) {
            sent = inventory.copy();
            inventoryScreen.addCarriedTo(sent);
        }
        connection.send(new Message.PlayerSnapshot(new PlayerSave.State(player.position.x, player.position.y,
                player.position.z, camera.yaw(), camera.pitch(), player.isFlying(), player.isNoclip()),
                sent.toBytes()));
    }

    private void logEnvironment() {
        String renderer = glGetString(GL_RENDERER);
        System.out.println("[ft_minecraft] Java     : " + System.getProperty("java.version")
                + " (" + System.getProperty("java.vendor") + ") sur "
                + System.getProperty("os.name") + " " + System.getProperty("os.arch"));
        System.out.println("[ft_minecraft] LWJGL    : " + Version.getVersion());
        System.out.println("[ft_minecraft] OpenGL   : " + glGetString(GL_VERSION));
        System.out.println("[ft_minecraft] GLSL     : " + glGetString(GL_SHADING_LANGUAGE_VERSION));
        System.out.println("[ft_minecraft] Fabricant: " + glGetString(GL_VENDOR));
        System.out.println("[ft_minecraft] GPU      : " + renderer);
        gpuName = renderer == null ? "?" : renderer.split("/")[0];
        gpuVendor = String.valueOf(glGetString(GL_VENDOR)).split(" ")[0];
        glVersion = "OpenGL " + glGetString(GL_VERSION);
        System.out.println("[ft_minecraft] Fenêtre  : " + window.width() + "x" + window.height());

        String lower = renderer == null ? "" : renderer.toLowerCase(Locale.ROOT);
        if (lower.contains("llvmpipe") || lower.contains("softpipe") || lower.contains("swiftshader")) {
            System.out.println("[ft_minecraft] ATTENTION : rendu logiciel (CPU), pas d'accélération GPU."
                    + " Les performances seront très mauvaises.");
        }
    }

    /** Pose le joueur sur le sol en (x, z). */
    private void placePlayerOnGround(double x, double z) {
        int ground = generator.height((int) Math.floor(x), (int) Math.floor(z));
        player.teleport(x, Math.max(ground, TerrainGenerator.SEA_LEVEL) + 1.0, z);
    }

    /** La caméra est aux yeux du joueur. */
    private void followPlayer() {
        camera.position.set(player.position.x, player.eyeY(), player.position.z);
    }

    /** Touche de test : saute au cœur du biome demandé le plus proche. */
    private void teleportToBiome(Biome biome) {
        int x = (int) Math.floor(player.position.x);
        int z = (int) Math.floor(player.position.z);
        int[] target = generator.findNearest(biome, x, z);
        if (target == null) {
            System.out.println("[ft_minecraft] Aucun biome « " + biome.label + " » trouvé à proximité");
            return;
        }
        placePlayerOnGround(target[0] + 0.5, target[1] + 0.5);
        System.out.println("[ft_minecraft] Biome « " + biome.label + " » en " + target[0] + ", " + target[1]);
    }

    private Biome currentBiome() {
        return generator.biomeAt((int) Math.floor(camera.position.x), (int) Math.floor(camera.position.z));
    }

    private MusicPlayer.Situation musicSituation() {
        int x = (int) Math.floor(camera.position.x);
        int z = (int) Math.floor(camera.position.z);
        boolean underground = camera.position.y < generator.height(x, z) - 6;
        MusicPlayer.Place place = underground ? MusicPlayer.Place.CAVE : MusicPlayer.Place.of(currentBiome());
        return new MusicPlayer.Situation(place, day.daylight() < 0.3f);
    }

    /** Commande /musique qui coupe ou remet la musique. */
    private void musicCommand(String argument) {
        String answer;
        if (argument.isEmpty()) {
            music.setOn(!music.isOn());
            answer = music.isOn() ? "Musique activée" : "Musique coupée";
        } else if (argument.equals("suivante")) {
            music.next();
            answer = "Morceau suivant...";
        } else if (argument.matches("\\d{1,3}") && Integer.parseInt(argument) <= 100) {
            music.setVolume(Integer.parseInt(argument) / 100f);
            answer = "Volume de la musique : " + argument + " %";
        } else {
            answer = "Usage : /musique, /musique suivante, /musique 0 à 100";
        }
        chat.add("", answer, glfwGetTime());
    }

    private void update(float dt) {
        music.update(dt);
        receiveMessages();
        if (disconnectReason != null) {
            if (input.wasPressed(GLFW_KEY_ESCAPE) || input.wasPressed(GLFW_KEY_ENTER)) {
                window.requestClose();
            }
            return; // plus rien ne bouge
        }
        hurtFlash = Math.max(0, hurtFlash - dt);
        if (dead) {
            // Écran de mort : le monde continue autour, on attend Entrée pour réapparaître.
            if (input.wasPressed(GLFW_KEY_ENTER) || input.wasPressed(GLFW_KEY_KP_ENTER)) {
                respawn();
            } else if (input.wasPressed(GLFW_KEY_ESCAPE)) {
                window.requestClose();
            }
            updateOthers(dt);
            sendUpdates(dt);
            return;
        }
        if (chat.isOpen()) {
            String said = chat.update(input);
            if (said != null && said.startsWith("/musique")) {
                musicCommand(said.substring("/musique".length()).trim());
            } else if (said != null) {
                connection.send(new Message.ChatSend(said));
            }
        } else if (input.wasPressed(GLFW_KEY_ENTER) || input.wasPressed(GLFW_KEY_KP_ENTER)) {
            chat.open(input);
        }
        boolean menu = inventoryScreen.isOpen();
        if (menu) {
            if (inventoryScreen.update(input, inventory, window.width(), window.height())) {
                inventoryChanged = true;
            }
            if (input.wasPressed(GLFW_KEY_E) || input.wasPressed(GLFW_KEY_ESCAPE)) {
                closeInventory();
                input.setCaptured(true);
            }
        } else if (!chat.isOpen() && input.wasPressed(GLFW_KEY_E)) {
            inventoryScreen.open();
            input.setCaptured(false);
            menu = true;
        }
        if (input.wasPressed(GLFW_KEY_ESCAPE) && !menu) {
            if (input.isCaptured()) {
                input.setCaptured(false);
            } else {
                window.requestClose();
            }
        }
        if (input.leftClicked() && !input.isCaptured() && !chat.isOpen() && !menu) {
            input.setCaptured(true);
            ignoreClick = true;
        }
        if (input.wasPressed(GLFW_KEY_V)) {
            window.toggleVsync();
            System.out.println("[ft_minecraft] vsync " + (window.vsync() ? "activée" : "désactivée"));
        }
        if (input.wasPressed(GLFW_KEY_F3)) {
            debugVisible = !debugVisible;
            System.out.println(statsLine());
        }
        if (input.wasPressed(GLFW_KEY_F11)) {
            window.toggleFullscreen();
        }
        if (input.wasPressed(GLFW_KEY_F1)) {
            hudVisible = !hudVisible;
        }
        if (input.wasPressed(GLFW_KEY_F2)) {
            screenshotRequested = true;
        }
        if (input.wasPressed(GLFW_KEY_G) && !menu) {
            Biome[] biomes = Biome.values();
            teleportToBiome(biomes[nextBiome]);
            nextBiome = (nextBiome + 1) % biomes.length;
        }
        // Changement du bloc en main : rangée de chiffres du clavier ou molette.
        for (int i = 0; i < Inventory.HOTBAR_SIZE && !menu; i++) {
            if (input.wasPressed(GLFW_KEY_1 + i)) {
                inventory.select(i);
            }
        }
        if (input.scrollSteps() != 0 && !menu) {
            inventory.select(inventory.selectedSlot() - input.scrollSteps());
        }

        float yaw = input.mouseDeltaX() * MOUSE_SENSITIVITY;
        float pitch = -input.mouseDeltaY() * MOUSE_SENSITIVITY;
        if (input.isDown(GLFW_KEY_RIGHT)) yaw += KEY_LOOK_SPEED * dt;
        if (input.isDown(GLFW_KEY_LEFT)) yaw -= KEY_LOOK_SPEED * dt;
        if (input.isDown(GLFW_KEY_UP)) pitch += KEY_LOOK_SPEED * dt;
        if (input.isDown(GLFW_KEY_DOWN)) pitch -= KEY_LOOK_SPEED * dt;
        camera.rotate(yaw, pitch);

        if (input.wasPressed(GLFW_KEY_F)) {
            player.setFlying(!player.isFlying());
            System.out.println("[ft_minecraft] vol " + (player.isFlying() ? "activé" : "désactivé"));
        }
        // L'heure appartient au serveur : on lui demande d'accélérer, et on avance à la vitesse qu'il donne.
        boolean fastTime = input.isDown(GLFW_KEY_T);
        if (fastTime != fastTimeRequested) {
            fastTimeRequested = fastTime;
            connection.send(new Message.TimeSpeed(fastTime));
        }
        day.advance(dt, timeSpeed);
        if (input.wasPressed(GLFW_KEY_O)) {
            shadowsEnabled = !shadowsEnabled;
            System.out.println("[ft_minecraft] ombres " + (shadowsEnabled ? "activées" : "désactivées"));
        }
        if (input.wasPressed(GLFW_KEY_K)) {
            ambientOcclusionEnabled = !ambientOcclusionEnabled;
            System.out.println("[ft_minecraft] occlusion ambiante " + (ambientOcclusionEnabled ? "activée" : "désactivée"));
        }
        if (input.wasPressed(GLFW_KEY_N)) {
            player.setNoclip(!player.isNoclip());
            System.out.println("[ft_minecraft] traversée des blocs en vol "
                    + (player.isNoclip() ? "activée" : "désactivée"));
        }

        // Déplacement : ZQSD sur AZERTY et WASD sur QWERTY.
        controls.forward = (input.isDown(GLFW_KEY_W) ? 1 : 0) - (input.isDown(GLFW_KEY_S) ? 1 : 0);
        controls.right = (input.isDown(GLFW_KEY_D) ? 1 : 0) - (input.isDown(GLFW_KEY_A) ? 1 : 0);
        controls.yaw = camera.yaw();
        controls.jump = input.isDown(GLFW_KEY_SPACE);
        controls.descend = input.isDown(GLFW_KEY_LEFT_SHIFT);
        controls.sprint = input.isDown(GLFW_KEY_LEFT_CONTROL);
        controls.boost = input.isDown(GLFW_KEY_B);
        if (menu) {
            controls.forward = 0;
            controls.right = 0;
            controls.jump = false;
            controls.descend = false;
            controls.sprint = false;
            controls.boost = false;
        }
        double previousVelocityY = player.velocity.y;
        player.update(world, controls, dt);
        hand.update(dt, Math.hypot(player.velocity.x, player.velocity.z), player.isOnGround());
        playerSounds.update(world, player, previousVelocityY, dt);

        boolean sprinting = controls.sprint && (controls.forward != 0 || controls.right != 0);
        float targetFov = sprinting ? SPRINT_FOV : BASE_FOV;
        fov += (targetFov - fov) * Math.min(1f, dt * 10f);
        camera.setFov(fov);

        player.position.x += options.autoFlySpeed() * dt;
        followPlayer();
        camera.direction(lookDirection);
        sound.setListener(camera.position, lookDirection);
        acoustics.update(world, camera.position, dt);
        sound.setEnvironment(cameraUnderwater(), acoustics.cave());
        interact(dt);

        // Jet du bloc tenu.
        if (input.wasPressed(GLFW_KEY_Q) && !menu) {
            tossHeldBlock(input.isDown(GLFW_KEY_LEFT_CONTROL) || input.isDown(GLFW_KEY_RIGHT_CONTROL));
        }
        updateOthers(dt);
        sendUpdates(dt);
    }

    /** Ce qui bouge autour de nous : les autres joueurs, les monstres, les objets au sol, les nuages. */
    private void updateOthers(float dt) {
        for (RemotePlayer other : remotePlayers.values()) {
            other.update(dt);
        }
        for (RemotePlayer mob : mobs.values()) {
            mob.update(dt);
        }
        entitySounds.update(world, remotePlayers.values(), mobs.values(), dt);
        remotePlayers.values().removeIf(RemotePlayer::isDeathOver);
        mobs.values().removeIf(RemotePlayer::isDeathOver);
        items.update(dt, myId, player.position, remotePlayers);
        clouds.update(camera.position, dt);
    }

    /** Notre position au serveur 20 fois par seconde, et l'état complet de temps en temps. */
    private void sendUpdates(float dt) {
        moveTimer += dt;
        if (moveTimer >= MOVE_INTERVAL) {
            moveTimer = 0;
            sendMove();
            if (inventoryChanged) {
                inventoryChanged = false;
                sendSnapshot();
            }
        }
        snapshotTimer += dt;
        if (snapshotTimer >= SNAPSHOT_INTERVAL) {
            snapshotTimer = 0;
            sendSnapshot();
        }
    }

    /** Retour à la vie, au point de départ, avec toute sa vie. */
    private void respawn() {
        dead = false;
        health = Player.MAX_HEALTH;
        connection.send(new Message.Respawn());
        placePlayerOnGround(options.startX(), options.startZ());
        player.velocity.set(0, 0, 0);
        player.push.set(0, 0, 0);
        followPlayer();
        sendMove();
        input.setCaptured(true);
    }

    /** Toute modification du monde par le joueur passe par ici : bloc, sauvegarde, remaillage. */
    private boolean changeBlock(int x, int y, int z, Block block) {
        if (!world.setBlock(x, y, z, block)) {
            return false;
        }
        edits.record(x, y, z, block);
        streamer.blockChanged(x, z);
        connection.send(new Message.SetBlock(x, y, z, block.id()));
        return true;
    }

    /** Jette devant soi un exemplaire du bloc en main, ou toute la pile. */
    private void tossHeldBlock(boolean wholeStack) {
        Block held = inventory.held();
        if (held == null) {
            return;
        }
        int slot = inventory.selectedSlot();
        int count = wholeStack ? inventory.count(slot) : 1;
        inventory.set(slot, held, inventory.count(slot) - count);
        inventoryChanged = true;
        toss(held, count);
    }

    /** Lance un bloc devant soi. */
    private void toss(Block block, int count) {
        camera.direction(lookDirection);
        connection.send(new Message.TossItem(block.id(), count, camera.position.x, camera.position.y - 0.3,
                camera.position.z, (float) lookDirection.x, (float) lookDirection.y, (float) lookDirection.z));
    }

    /** Affiche la liste des joueurs connectés. */
    private void drawPlayerList() {
        List<String> names = new ArrayList<>();
        names.add(options.name());
        for (RemotePlayer other : remotePlayers.values()) {
            names.add(other.name);
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);
        String title = "Joueurs connectés (" + names.size() + ")";

        int width = window.width();
        int scale = TextRenderer.autoScale(width, window.height());
        text.begin(width, window.height(), scale);
        float widest = text.width(title);
        for (String name : names) {
            widest = Math.max(widest, text.width(name));
        }
        float line = text.lineHeight() + scale;
        float boxWidth = widest + 12 * scale;
        float boxHeight = (names.size() + 1) * line + 6 * scale;
        float top = 8 * scale;
        text.rect((width - boxWidth) / 2, top, boxWidth, boxHeight, 0x90000000);
        text.text(title, (width - text.width(title)) / 2, top + 3 * scale, 0xFFFFFF60, true);
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            text.text(name, (width - text.width(name)) / 2, top + 3 * scale + (i + 1) * line, 0xFFFFFFFF, true);
        }
        text.end();
    }

    /** L'écran d'inventaire jette une pile. */
    private void tossFromScreen(Block block, int count) {
        inventoryChanged = true;
        toss(block, count);
    }

    /** Ferme l'écran d'inventaire. */
    private void closeInventory() {
        if (inventoryScreen.isOpen()) {
            inventoryScreen.close(inventory);
            inventoryChanged = true;
        }
    }

    /** Vise le bloc au centre de l'écran, puis casse ou pose. */
    private void interact(float dt) {
        aim();
        if (!input.isCaptured()) {
            return;
        }
        if (!input.isLeftDown()) {
            ignoreClick = false;
            breakTimer = 0;
        }
        if (!input.isRightDown()) {
            placeTimer = 0;
        }
        breakTimer -= dt;
        placeTimer -= dt;

        boolean acted = false;
        RemotePlayer aimedMob = input.isLeftDown() && !ignoreClick && breakTimer <= 0 ? aimedMob() : null;
        if (aimedMob != null) {
            connection.send(new Message.AttackMob(aimedMob.id)); // le serveur décide si le coup part
            swingArm();
            breakTimer = ATTACK_INTERVAL;
        } else if (hasTarget && input.isLeftDown() && !ignoreClick && breakTimer <= 0) {
            breakBlock(target.x, target.y, target.z);
            breakTimer = ACTION_INTERVAL;
            acted = true;
        } else if (hasTarget && input.isRightDown() && placeTimer <= 0) {
            placeBlock();
            placeTimer = ACTION_INTERVAL;
            acted = true;
        } else if (input.isLeftDown() && !ignoreClick && breakTimer <= 0) {
            swingArm(); // coup dans le vide
            breakTimer = ATTACK_INTERVAL;
        }
        if (acted) {
            swingArm();
            aim(); // Le bloc visé n'est plus le même
        }
    }

    /** Coup de bras */
    private void swingArm() {
        hand.swing();
        connection.send(new Message.Swing());
    }

    private void aim() {
        camera.direction(lookDirection);
        hasTarget = Raycast.cast(world, camera.position.x, camera.position.y, camera.position.z,
                lookDirection.x, lookDirection.y, lookDirection.z, REACH, target);
    }

    /** Le monstre au centre de l'écran, à portée et devant le bloc visé. */
    private RemotePlayer aimedMob() {
        double ox = camera.position.x, oy = camera.position.y, oz = camera.position.z;
        double limit = REACH;
        if (hasTarget) { // un monstre derrière un mur ne peut pas être frappé
            limit = Math.min(limit, rayBox(ox, oy, oz, target.x, target.y, target.z, target.x + 1, target.y + 1, target.z + 1));
        }
        RemotePlayer best = null;
        double half = Player.WIDTH / 2;
        for (RemotePlayer mob : mobs.values()) {
            if (mob.isDying()) {
                continue;
            }
            double t = rayBox(ox, oy, oz, mob.position.x - half, mob.position.y, mob.position.z - half,
                    mob.position.x + half, mob.position.y + ZOMBIE_HEIGHT, mob.position.z + half);
            if (t <= limit) {
                limit = t;
                best = mob;
            }
        }
        return best;
    }

    /** Distance le long du regard jusqu'à la boîte donnée (méthode des « tranches »), l'infini si on la manque. */
    private double rayBox(double ox, double oy, double oz, double minX, double minY, double minZ,
                          double maxX, double maxY, double maxZ) {
        double[] origin = {ox, oy, oz};
        double[] dir = {lookDirection.x, lookDirection.y, lookDirection.z};
        double[] min = {minX, minY, minZ};
        double[] max = {maxX, maxY, maxZ};
        double near = 0;
        double far = Double.POSITIVE_INFINITY;
        for (int axis = 0; axis < 3; axis++) {
            if (Math.abs(dir[axis]) < 1e-9) {
                if (origin[axis] < min[axis] || origin[axis] > max[axis]) {
                    return Double.POSITIVE_INFINITY; // parallèle à cette tranche, et en dehors
                }
                continue;
            }
            double t1 = (min[axis] - origin[axis]) / dir[axis];
            double t2 = (max[axis] - origin[axis]) / dir[axis];
            near = Math.max(near, Math.min(t1, t2));
            far = Math.min(far, Math.max(t1, t2));
        }
        return near <= far ? near : Double.POSITIVE_INFINITY;
    }

    private void breakBlock(int x, int y, int z) {
        Block block = Block.byId(world.blockId(x, y, z));
        if (block == Block.AIR || !changeBlock(x, y, z, leftBehind(block, x, y, z))) {
            return;
        }
        SoundMaterial material = SoundMaterial.of(block);
        if (material != null) {
            sound.play(material.dug, x + 0.5, y + 0.5, z + 0.5, material.dugGain);
        }
        // Le serveur fait tomber l'objet du bloc, chez tout le monde.
        Block above = Block.byId(world.blockId(x, y + 1, z));
        if (above.plant || above == Block.CACTUS) {
            breakBlock(x, y + 1, z);
        }
    }

    /** Ce qui reste à la place d'un bloc cassé. */
    private Block leftBehind(Block block, int x, int y, int z) {
        if (block == Block.ICE && Block.byId(world.blockId(x, y - 1, z)) != Block.AIR) {
            return Block.WATER;
        }
        return Block.AIR;
    }

    private void placeBlock() {
        Block held = inventory.held();
        if (held == null) {
            return;
        }
        // On pose contre la face visée ; sur une plante, on prend directement sa place.
        int x = target.x + target.faceX;
        int y = target.y + target.faceY;
        int z = target.z + target.faceZ;
        if (Block.byId(world.blockId(target.x, target.y, target.z)).plant) {
            x = target.x;
            y = target.y;
            z = target.z;
        } else if (target.faceX == 0 && target.faceY == 0 && target.faceZ == 0) {
            return; // on a la tête dans le bloc visé : aucune face où poser
        }
        if (y < 1 || y > Chunk.HEIGHT - 2) {
            return;
        }
        Block current = Block.byId(world.blockId(x, y, z));
        if (current != Block.AIR && current != Block.WATER && !current.plant) {
            return; // la place est prise
        }
        if (held.isSolid() && player.intersectsBlock(x, y, z)) {
            return; // on ne s'emmure pas soi-même
        }
        if (held.plant && !Block.byId(world.blockId(x, y - 1, z)).isSolid()) {
            return; // une plante a besoin d'un sol
        }
        if (changeBlock(x, y, z, held)) {
            inventory.removeHeld();
            inventoryChanged = true;
            SoundMaterial material = SoundMaterial.of(held);
            if (material != null) {
                sound.play(material.place, x + 0.5, y + 0.5, z + 0.5, material.placeGain);
            }
        }
    }

    private String playerState() {
        if (player.isFlying()) return player.isNoclip() ? "vol (traverse les blocs)" : "vol";
        if (player.isSwimming()) return "nage";
        return player.isOnGround() ? "au sol" : "en l'air";
    }

    private void render() {
        if (shadowsEnabled && day.lightColor().lengthSquared() > 1e-4f) {
            shadowMap.update(camera.position, day.lightDirection());
            worldRenderer.renderShadows(camera, shadowMap);
        } else {
            worldRenderer.renderShadows(camera, null);
        }
        // Toute la scène se dessine hors écran, pour que l'occlusion ambiante puisse relire sa profondeur.
        scene.ensureSize(window.width(), window.height());
        scene.bind();
        boolean underwater = cameraUnderwater();
        float brightness = 0.15f + 0.85f * day.daylight(); // pour ce qui n'a pas de vraie lumière
        if (underwater) {
            WATER_FOG_COLOR.mul(brightness, fogColor); // l'eau aussi s'assombrit la nuit
        } else {
            fogColor.set(day.horizonColor()); // le brouillard se fond dans l'horizon
        }
        float fogStart = underwater ? WATER_FOG_START : RENDER_DISTANCE * 0.65f;
        float fogEnd = underwater ? WATER_FOG_END : RENDER_DISTANCE;
        glClearColor(fogColor.x, fogColor.y, fogColor.z, 1f);
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);

        float aspect = (float) window.width() / window.height();
        if (!underwater) {
            skyRenderer.render(camera, aspect, day);
        }
        worldRenderer.setLighting(day.lightDirection(), day.lightColor(), day.ambient());
        worldRenderer.renderOpaque(camera, aspect, fogColor, fogStart, fogEnd, RENDER_DISTANCE);
        worldRenderer.bindTextures(0);
        itemRenderer.render(camera, aspect, items.all(), brightness);
        playerRenderer.render(camera, aspect, remotePlayers.values(), mobs.values(), day.lightDirection(),
                day.lightColor(), day.ambient(), fogColor, fogStart, fogEnd);
        if (ambientOcclusionEnabled && !underwater) {
            // Avant l'eau : ses surfaces n'écrivent pas de profondeur, l'effet ne les verrait pas.
            ambientOcclusion.apply(scene, camera.projection(aspect));
        }
        if (!underwater) {
            clouds.render(camera, aspect, day, fogColor);
        }
        worldRenderer.renderWater(camera, fogColor, fogStart, fogEnd); // la transparence en dernier

        boolean playing = disconnectReason == null && !dead; // déconnecté : plus de viseur ni d'interface
        if (hasTarget && playing) {
            overlay.drawBlockOutline(camera, aspect, target.x, target.y, target.z);
        }
        if (hudVisible && playing) {
            drawHand(aspect, brightness);
            drawNameTags(aspect);
            overlay.drawCrosshair(window.width(), window.height());
            hud.draw(inventory, health, window.width(), window.height(), glfwGetTime());
        }
        if (input.isDown(GLFW_KEY_TAB) && playing && !chat.isOpen() && !inventoryScreen.isOpen()) {
            drawPlayerList();
        }
        if (inventoryScreen.isOpen() && playing) {
            inventoryScreen.draw(inventory, input, window.width(), window.height());
        }
        if (hurtFlash > 0 && playing) {
            drawHurtFlash();
        }
        if (playing && (hudVisible || chat.isOpen())) {
            chat.draw(text, window.width(), window.height(), glfwGetTime());
        }
        if (debugVisible) {
            drawDebugOverlay();
        }
        if (disconnectReason != null) {
            drawDisconnectScreen();
        } else if (dead) {
            drawDeathScreen();
        }
        scene.blitToScreen();
    }

    /** Le monde figé, assombri, et au milieu la raison de la déconnexion. */
    private void drawDisconnectScreen() {
        int scale = TextRenderer.autoScale(window.width(), window.height());
        text.begin(window.width(), window.height(), scale);
        text.rect(0, 0, window.width(), window.height(), 0xA0000000);
        List<String> lines = new ArrayList<>();
        lines.add("Déconnecté du serveur");
        lines.add("");
        lines.addAll(text.wrap(disconnectReason, window.width() * 9 / 10));
        lines.add("");
        lines.add("Échap ou Entrée pour quitter");
        int lineHeight = text.lineHeight() + 2 * scale;
        float top = (window.height() - lines.size() * lineHeight) / 2f;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            int color = i == 0 ? 0xFFFFFFFF : i == lines.size() - 1 ? 0xFFA0A0A0 : 0xFFE0E0E0;
            text.text(line, (window.width() - text.width(line)) / 2f, top + i * lineHeight, color, true);
        }
        text.end();
    }

    private static final double NAME_TAG_DISTANCE = 64; // au-delà, on n'affiche plus les pseudos

    /** Dessin du bras ou du bloc tenu */
    private void drawHand(float aspect, float brightness) {
        glClear(GL_DEPTH_BUFFER_BIT);
        worldRenderer.bindTextures(0);
        viewRotation.identity().rotateX(-camera.pitch()).rotateY(camera.yaw());
        viewRotation.transformDirection(lightInView.set(day.lightDirection()));
        hand.render(playerRenderer, itemRenderer, inventory.held(), aspect, lightInView, day.lightColor(),
                day.ambient(), brightness);
    }

    /** L'écran rougit quand on prend un coup. */
    private void drawHurtFlash() {
        int alpha = (int) (110 * hurtFlash / HURT_FLASH_TIME);
        text.begin(window.width(), window.height(), 1);
        text.rect(0, 0, window.width(), window.height(), (alpha << 24) | 0xC00000);
        text.end();
    }

    /** Écran de mort. */
    private void drawDeathScreen() {
        int scale = TextRenderer.autoScale(window.width(), window.height());
        text.begin(window.width(), window.height(), scale);
        text.rect(0, 0, window.width(), window.height(), 0x80500000);
        String[] lines = {"Vous êtes mort !", "", "Entrée pour réapparaître", "Échap pour quitter"};
        int lineHeight = text.lineHeight() + 2 * scale;
        float top = (window.height() - lines.length * lineHeight) / 2f;
        for (int i = 0; i < lines.length; i++) {
            int color = i == 0 ? 0xFFFFFFFF : 0xFFD0D0D0;
            text.text(lines[i], (window.width() - text.width(lines[i])) / 2f, top + i * lineHeight, color, true);
        }
        text.end();
    }

    /** Pseudo de chaque autre joueur proche, au-dessus de sa tête, sur un fond sombre. */
    private void drawNameTags(float aspect) {
        if (remotePlayers.isEmpty()) {
            return;
        }
        int scale = TextRenderer.autoScale(window.width(), window.height());
        text.begin(window.width(), window.height(), scale);
        for (RemotePlayer other : remotePlayers.values()) {
            double dx = other.position.x - camera.position.x;
            double dy = other.position.y + 2.1 - camera.position.y; // un peu au-dessus de la tête
            double dz = other.position.z - camera.position.z;
            if (dx * dx + dy * dy + dz * dz > NAME_TAG_DISTANCE * NAME_TAG_DISTANCE) {
                continue;
            }
            // Du monde à l'écran : la même projection que pour le rendu, puis en pixels.
            camera.viewProjection(aspect).transform(projected.set((float) dx, (float) dy, (float) dz, 1f));
            if (projected.w < 0.1f) {
                continue;
            }
            float screenX = (projected.x / projected.w * 0.5f + 0.5f) * window.width();
            float screenY = (0.5f - projected.y / projected.w * 0.5f) * window.height();
            int width = text.width(other.name);
            float left = screenX - width / 2f;
            float top = screenY - text.lineHeight();
            text.rect(left - 2 * scale, top, width + 3 * scale, text.lineHeight(), 0x60000000);
            text.text(other.name, left, top, 0xFFFFFFFF, false);
        }
        text.end();
    }

    private boolean cameraUnderwater() {
        int x = (int) Math.floor(camera.position.x);
        int y = (int) Math.floor(camera.position.y);
        int z = (int) Math.floor(camera.position.z);
        if (world.blockId(x, y, z) != Block.WATER.ordinal()) {
            return false;
        }
        Block above = Block.byId(world.blockId(x, y + 1, z));
        boolean lowered = above != Block.WATER && !above.opaque;
        return !lowered || camera.position.y - y < 0.875;
    }

    // Couleurs de l'écran de debug.
    private static final int DEBUG_TEXT = 0xFFE0E0E0;
    private static final int DEBUG_PANEL = 0x90505050;

    /** Écran de debug (F3). */
    private void drawDebugOverlay() {
        int x = (int) Math.floor(player.position.x);
        int y = (int) Math.floor(player.position.y);
        int z = (int) Math.floor(player.position.z);
        int cx = x >> Chunk.SIZE_BITS;
        int cz = z >> Chunk.SIZE_BITS;
        float yaw = Math.floorMod(Math.round(camera.yawDegrees()), 360);
        String[] left = {
                "ft_minecraft (Java " + Runtime.version().feature() + ", LWJGL " + Version.getVersion() + ")",
                String.format(Locale.ROOT, "%.0f fps (%.2f ms)  vsync %s", lastFps, lastFrameMs, window.vsync() ? "on" : "off"),
                "T : " + grouped(worldRenderer.drawnTriangles()) + " triangles  C : " + grouped(worldRenderer.drawnCubes()) + " cubes",
                "Chunks : " + worldRenderer.drawnChunks() + " dessinés / " + worldRenderer.meshCount() + " maillés / "
                        + streamer.loadedChunks() + " chargés",
                String.format(Locale.ROOT, "En cours : %d générations, %d maillages, %d envois GPU (%.0f µs)",
                        streamer.generatingCount(), streamer.meshingCount(), streamer.uploadBacklog(),
                        streamer.averageUploadMicros()),
                "Ombres : " + (shadowsEnabled ? worldRenderer.shadowChunks() + " chunks" : "non")
                        + "  Occlusion : " + (ambientOcclusionEnabled ? "oui" : "non"),
                "",
                String.format(Locale.ROOT, "XYZ : %.3f / %.5f / %.3f", player.position.x, player.position.y, player.position.z),
                "Bloc : " + x + " " + y + " " + z,
                "Chunk : " + (x & (Chunk.SIZE - 1)) + " " + y + " " + (z & (Chunk.SIZE - 1)) + " dans " + cx + " " + cz,
                String.format(Locale.ROOT, "Direction : %s (%.1f / %.1f)", facing(yaw), yaw, camera.pitchDegrees()),
                "Biome : " + currentBiome().label,
                "État : " + playerState() + "  Heure : " + day.clock(),
                "Objets au sol : " + items.count() + "  Monstres : " + mobs.size()
                        + "  Joueurs en ligne : " + (remotePlayers.size() + 1),
                "",
                heldText().substring(0, 1).toUpperCase(Locale.ROOT) + heldText().substring(1),
        };
        Runtime runtime = Runtime.getRuntime();
        long used = (runtime.totalMemory() - runtime.freeMemory()) >> 20;
        long max = runtime.maxMemory() >> 20;
        String[] right = {
                "Java : " + System.getProperty("java.version") + " " + System.getProperty("os.arch"),
                "Mémoire : " + (100 * used / max) + "% " + used + "/" + max + " Mo",
                "Graine : " + generator.seed(),
                "",
                "Affichage : " + window.width() + "x" + window.height() + " (" + gpuVendor + ")",
                gpuName,
                glVersion,
                "",
                "_Bloc visé",
                hasTarget ? Block.byId(world.blockId(target.x, target.y, target.z)).displayName() : "aucun",
                hasTarget ? target.x + " " + target.y + " " + target.z : "",
        };

        int scale = TextRenderer.autoScale(window.width(), window.height());
        text.begin(window.width(), window.height(), scale);
        int lineHeight = text.lineHeight();
        int margin = 2 * scale;
        for (int i = 0; i < left.length; i++) {
            debugLine(left[i], margin, margin + i * lineHeight, scale);
        }
        int shift = 0;
        for (int i = 0; i < right.length; i++) {
            String line = right[i].startsWith("_") ? right[i].substring(1) : right[i];
            int lineX = window.width() - margin - text.width(line) + scale;
            while (!line.isEmpty() && i + shift < left.length
                    && margin + text.width(left[i + shift]) + 6 * scale > lineX - scale) {
                shift++;
            }
            int top = margin + (i + shift) * lineHeight;
            debugLine(line, lineX, top, scale);
            if (right[i].startsWith("_")) {
                text.rect(lineX, top + 8 * scale, text.width(line) - scale, scale, DEBUG_TEXT);
            }
        }
        text.end();
    }

    /** Une ligne de l'écran de debug sur son fond gris. */
    private void debugLine(String line, int x, int top, int scale) {
        if (line.isEmpty()) {
            return;
        }
        text.rect(x - scale, top, text.width(line) + scale, text.lineHeight(), DEBUG_PANEL);
        text.text(line, x, top, DEBUG_TEXT, false);
    }

    private static String grouped(long value) {
        return String.format(Locale.ROOT, "%,d", value).replace(',', ' ');
    }

    private static String facing(float yawDegrees) {
        String[] names = {"nord (vers -Z)", "est (vers +X)", "sud (vers +Z)", "ouest (vers -X)"};
        return names[Math.round(yawDegrees / 90f) % 4];
    }

    private String heldText() {
        Block held = inventory.held();
        int slot = inventory.selectedSlot();
        return "main " + (slot + 1) + " : " + (held == null ? "vide" : held.displayName() + " x" + inventory.count(slot));
    }

    private void updateTitle() {
        // Affichage des FPS dans le titre.
        window.setTitle(String.format(Locale.ROOT, "%s | %.0f FPS", TITLE, lastFps));
    }

    /** Statistiques sur une ligne. */
    private String statsLine() {
        return String.format(Locale.ROOT,
                "[ft_minecraft] %.0f FPS (%.2f ms) | vsync %s | %dx%d | chunks : %d dessinés, %d maillés,"
                        + " %d chargés | en cours : %d générations, %d maillages, %d envois GPU en attente"
                        + " | envoi GPU moyen %.0f µs | %d triangles dessinés | pos %.1f %.1f %.1f | biome %s | %s"
                        + " | ombres : %d chunks | %d objets au sol | barre : %s",
                lastFps, lastFrameMs, window.vsync() ? "on" : "off", window.width(), window.height(),
                worldRenderer.drawnChunks(), worldRenderer.meshCount(), streamer.loadedChunks(),
                streamer.generatingCount(), streamer.meshingCount(), streamer.uploadBacklog(),
                streamer.averageUploadMicros(), worldRenderer.drawnTriangles(),
                player.position.x, player.position.y, player.position.z, currentBiome().label, playerState(),
                worldRenderer.shadowChunks(), items.count(), inventory.hotbarSummary());
    }

    /** Lit le framebuffer courant et l'enregistre en PNG dans ./screenshots. */
    private void saveScreenshot() {
        int w = window.width();
        int h = window.height();
        ByteBuffer pixels = MemoryUtil.memAlloc(w * h * 4);
        try {
            glPixelStorei(GL_PACK_ALIGNMENT, 1);
            glReadBuffer(GL_BACK);
            glReadPixels(0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE, pixels);

            BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int i = (y * w + x) * 4;
                    int rgb = ((pixels.get(i) & 0xFF) << 16) | ((pixels.get(i + 1) & 0xFF) << 8) | (pixels.get(i + 2) & 0xFF);
                    image.setRGB(x, h - 1 - y, rgb);
                }
            }
            File dir = new File("screenshots");
            if (!dir.isDirectory() && !dir.mkdirs()) {
                System.err.println("[ft_minecraft] Impossible de créer le dossier screenshots");
                return;
            }
            File file = new File(dir, "ft_minecraft_"
                    + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS")) + ".png");
            ImageIO.write(image, "png", file);
            System.out.println("[ft_minecraft] Capture enregistrée : " + file.getPath());
        } catch (Exception e) {
            System.err.println("[ft_minecraft] Capture d'écran impossible : " + e);
        } finally {
            MemoryUtil.memFree(pixels);
        }
    }

    /** Libère les ressources. */
    public void shutdown() {
        try {
            if (streamer != null) streamer.shutdown(); // d'abord les threads, ensuite les ressources GPU
            if (inventoryScreen != null && inventoryScreen.isOpen()) {
                inventoryScreen.close(inventory); // la pile tenue par la souris rentre avant la sauvegarde
            }
            if (connection != null && edits != null && connection.isOpen()) {
                sendSnapshot(); // Le serveur sauvegarde le joueur
                connection.send(new Message.Bye());
                if (localServer == null) {
                    connection.close();
                }
            }
            if (localServer != null) {
                localServer.stop(); 
            }
            if (playerRenderer != null) playerRenderer.delete();
            if (music != null) music.shutdown();
            if (sound != null) sound.shutdown();
            if (sound != null) sound.shutdown();
            if (itemRenderer != null) itemRenderer.delete();
            if (text != null) text.delete();
            if (clouds != null) clouds.delete();
            if (ambientOcclusion != null) ambientOcclusion.delete();
            if (scene != null) scene.delete();
            if (shadowMap != null) shadowMap.delete();
            if (skyRenderer != null) skyRenderer.delete();
            if (overlay != null) overlay.delete();
            if (worldRenderer != null) worldRenderer.delete();
            if (input != null) input.destroy();
        } catch (Throwable t) {
            System.err.println("[ft_minecraft] Erreur pendant la libération des ressources : " + t);
        } finally {
            if (window != null) window.destroy();
        }
    }
}
