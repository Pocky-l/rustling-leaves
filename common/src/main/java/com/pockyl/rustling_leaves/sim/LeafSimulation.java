package com.pockyl.rustling_leaves.sim;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * The leaf simulation. Runs once per game tick against a {@link Level} and never touches client classes, so the same
 * code runs in game tests on the server.
 *
 * <p>Leaves exist in two forms. Lying leaves are part of the {@link LitterField}: stacks in quarter-block cells that
 * form carpets and piles and cost almost nothing. Moving leaves are particles in the {@link LeafPool} with full
 * aerodynamics. A leaf turns into a particle when something moves it (a foot, a blast, the wind, a rake) and goes
 * back into the litter, exactly where and how it settled, when it comes to rest.
 *
 * <p>Units: blocks, ticks, radians.
 */
public final class LeafSimulation {
    public static final int DYING_TICKS = 30;

    private static final float GRAVITY = 0.0045F;
    private static final float DRAG_VERTICAL = 0.085F;
    private static final float DRAG_HORIZONTAL = 0.06F;
    /** Drag grows with relative air speed, so blasted leaves slow down quickly instead of flying like stones. */
    private static final float QUADRATIC_DRAG = 3.5F;
    private static final float FOLIAGE_DRAG = 2.5F;
    private static final float RAIN_PUSH = 0.0015F;
    private static final float MAX_SPEED = 2.0F;
    private static final float MAX_STEP = 0.4F;
    private static final int MAX_AIR_TICKS = 20 * 120;
    private static final int MAX_SLIDE_TICKS = 20 * 30;
    private static final int SETTLE_TICKS = 6;
    /** Floating leaves touch at this fraction of their half-size (their tips overlap a little). */
    private static final float LEAF_RADIUS = 0.8F;
    /** Gap over which floating leaves feel the meniscus pull towards each other and towards banks. */
    private static final float MENISCUS_RANGE = 0.2F;
    /** Below this speed a floating leaf counts as at rest (it calms the leaves touching it). */
    private static final float STILL_SPEED = 0.003F;
    /** Strength of that pull, blocks per tick squared: a slow creep, not a rush. */
    private static final float MENISCUS_PULL = 0.0004F;
    /**
     * Cell of the grid of floating leaves, blocks: about the reach of a leaf's neighbours, so a raft of thousands of
     * small leaves costs a few cells per leaf instead of every leaf of the main grid's 2-block cells.
     */
    private static final double FLOAT_CELL = 0.5;
    /** How far a floating neighbour may have moved since the grid was built this tick. */
    private static final float FLOAT_DRIFT = 0.1F;
    /**
     * How fast the drawn height of a leaf may move towards the waves of another mod, blocks per tick: faster than any
     * wave rises or falls, so a riding leaf follows it exactly, but a leaf that just landed or sank eases over.
     */
    private static final float WAVE_CATCH_UP = 0.15F;
    /** Distance over which the slope of such waves is measured under a floating leaf. */
    private static final double WAVE_PROBE = 0.25;
    /** Brightness of a soaked leaf. */
    public static final float WET_SHADE = 0.76F;
    /** Falling leaves farther than this from the camera cast no shadow. */
    public static final double SHADOW_RANGE = 24.0;
    /** Below this height of the sun (sin of its elevation, about 12 degrees) leaves cast no shadow. */
    public static final double SHADOW_MIN_SUN = 0.2;
    /** See {@link #sunSlope()}. */
    public static final double SHADOW_MAX_SLOPE = 2.5;
    /**
     * Light travelling farther than this from a leaf to the ground leaves no visible shadow: the sun's disc blurs it
     * away (a real leaf's shadow is sharp only close below it). At sunset the beam is long, so only leaves near the
     * ground still cast one - next to them, as in nature.
     */
    public static final double SHADOW_MAX_BEAM = 3.0;
    /** The surface under a leaf counts as level (the shadow lies flat on it) within this height difference. */
    private static final double SHADOW_LEVEL = 0.06;
    /** Blocks below a falling leaf searched for the ground its shadow falls on. */
    private static final int SHADOW_DEPTH = 6;
    /** Share of leaves that tumble instead of fluttering (in nature: long, stiff leaves). */
    private static final float TUMBLER_SHARE = 0.25F;
    /** Fire reaches litter this far above or below the point it was set at. */
    private static final double BURN_HEIGHT = 1.2;
    /** Leaves of a burning cell that stay a moment as burning particles. */
    private static final int BURNING_PER_CELL = 2;
    /** Colours of burning leaves: glowing embers and charred leaves. */
    private static final int EMBER = 0xF07A28;
    private static final int CHAR = 0x2A1C14;
    private static final float GROUND_FRICTION = 0.86F;
    private static final float LIFT_THRESHOLD = 0.045F;
    private static final float LIFT_SCALE = 8.0F;
    private static final int WIND_SAMPLES = 48;
    private static final int PARTICLES_PER_DISTURB = 24;
    /** Leaves per tick that visibly tumble down slumping piles. */
    private static final int CASCADE_PARTICLES = 12;
    /** Leaves at the bottom of a stack that a foot presses down instead of moving. */
    private static final int TRAMPLED = 2;
    private static final float LAYER = LitterField.LAYER;
    private static final int[] NEIGHBOR_X = {1, -1, 0, 0, 1, 1, -1, -1};
    private static final int[] NEIGHBOR_Z = {0, 0, 1, -1, 1, -1, 1, -1};
    private static final float CELL = LitterField.CELL;
    /** Leaves per eighth of a block of a leaf pile block drawn as litter. */
    private static final float LEAVES_PER_PILE_LAYER = 0.125F / LAYER;
    /** Leaves per cell that fly up when a pile block is broken; the rest of its leaves go with the block. */
    private static final int PILE_BURST = 3;
    /** Leaves per tick that fall onto growing piles (one per pile and tick). */
    private static final int PILE_LEAVES_PER_TICK = 6;
    private static final int MAX_GROWING_PILES = 64;
    /** Ticks a growing pile waits for its leaves to land before it counts what it still lacks. */
    private static final int PILE_SETTLE_TICKS = 20 * 10;
    /** Extra rounds of leaves for a growing pile that the wind keeps blowing them off. */
    private static final int PILE_ROUNDS = 3;

    private final LeafSettings settings;
    private final LeafPool pool;
    private final LeafListener listener;
    private final SpatialGrid grid;
    /** Only the floating leaves, on a finer grid: their neighbours are looked up every tick. */
    private final SpatialGrid floatGrid;
    private final Terrain terrain = new Terrain();
    private final LitterField field;
    private final LitterDecay decay;
    private final Wind wind = new Wind();
    private final List<Shockwave> shockwaves = new ArrayList<>();
    private final IntArrayList nearby = new IntArrayList();
    private final FastRandom random = new FastRandom(System.nanoTime());
    private final LitterField.Pose pose = new LitterField.Pose();
    private final float[] air = new float[3];
    /**
     * The block of the floating leaf being moved when water fills it and nothing in it is solid ({@code openBlockX} is
     * {@link Integer#MIN_VALUE} otherwise): every point of it is open water for {@link #openWater}.
     */
    private int openBlockX = Integer.MIN_VALUE;
    private int openBlockY;
    private int openBlockZ;
    private final double[] clear = new double[3];
    private final int[] direction = new int[1];
    private final LitterField.Spill spill = this::spill;
    private final BlockPos.MutableBlockPos pileProbe = new BlockPos.MutableBlockPos();
    private final BlockPos.MutableBlockPos waveProbe = new BlockPos.MutableBlockPos();
    private TreeLeaves pileLook;
    private WaterWaves waves = WaterWaves.NONE;
    private final List<GrowingPile> growingPiles = new ArrayList<>();
    private int tick;
    private int cascadeBudget;
    private double cameraX;
    private double cameraY;
    private double cameraZ;
    /** Direction to the sun (it moves east to west over the X axis); sunY <= 0 at night. */
    private double sunX;
    private double sunY = 1.0;
    private double sunZ;
    /** Tilt of the sun's path towards the south in degrees, as a shader pack sets it ({@code sunPathRotation}). */
    private float sunPathRotation;
    /** False while the renderer leaves out the shadows on the ground (under a shader pack): no surface lookups then. */
    private boolean groundShadows = true;
    private double slopeX;
    private double slopeZ;
    private Level level;

    public LeafSimulation(LeafSettings settings, int capacity, LeafListener listener) {
        this.settings = settings;
        this.listener = listener;
        pool = new LeafPool(capacity);
        grid = new SpatialGrid(capacity);
        floatGrid = new SpatialGrid(capacity, FLOAT_CELL);
        field = new LitterField(settings, terrain);
        decay = new LitterDecay(settings, field, terrain, random, this::crumble);
    }

    public LeafPool pool() {
        return pool;
    }

    public LitterField field() {
        return field;
    }

    public Wind wind() {
        return wind;
    }

    public LeafSettings settings() {
        return settings;
    }

    /** Runs one full tick: {@link #beginTick} followed by {@link #finishTick}. */
    public void tick(Level level, double cameraX, double cameraY, double cameraZ) {
        beginTick(level, cameraX, cameraY, cameraZ);
        finishTick();
    }

    /** Updates the wind and indexes the leaves; entity disturbances go between this and {@link #finishTick}. */
    public void beginTick(Level level, double cameraX, double cameraY, double cameraZ) {
        this.level = level;
        terrain.level = level;
        this.cameraX = cameraX;
        this.cameraY = cameraY;
        this.cameraZ = cameraZ;
        updateSun(level);
        tick++;
        wind.update(level, tick, settings, terrain, random, cameraX, cameraY, cameraZ);
        grid.rebuild(pool);
        floatGrid.rebuild(pool, LeafPool.FLOATING);
    }

    /** Applies explosions and the wind to the litter, moves every leaf and lets piles settle. */
    public void finishTick() {
        processShockwaves();
        windOnLitter();
        whirlwindsOnLitter();
        double despawn = settings.despawnRadius();
        double despawnSq = despawn * despawn;
        int highWater = pool.highWater();
        for (int i = 0; i < highWater; i++) {
            byte state = pool.state[i];
            if (state == LeafPool.FREE) {
                continue;
            }
            pool.savePrevious(i);
            double dx = pool.x[i] - cameraX;
            double dz = pool.z[i] - cameraZ;
            if (dx * dx + dz * dz > despawnSq) {
                pool.release(i);
                continue;
            }
            switch (state) {
                case LeafPool.FALLING -> tickFalling(i);
                case LeafPool.SLIDING -> tickSliding(i);
                case LeafPool.FLOATING -> tickFloating(i);
                case LeafPool.SINKING -> tickSinking(i);
                case LeafPool.DYING -> {
                    pool.x[i] += pool.vx[i];
                    pool.y[i] += pool.vy[i];
                    pool.z[i] += pool.vz[i];
                    pool.yaw[i] += pool.spinYaw[i];
                    if (--pool.life[i] <= 0) {
                        pool.release(i);
                    }
                }
                default -> {
                }
            }
            if (pool.lift[i] != 0.0F && pool.state[i] != LeafPool.FLOATING) {
                // Off the waves (sinking, blown away): drawn back down to where it really is.
                pool.lift[i] -= Mth.clamp(pool.lift[i], -WAVE_CATCH_UP, WAVE_CATCH_UP);
            }
        }
        if (!growingPiles.isEmpty()) {
            feedPiles();
        }
        if (level != null) {
            decay.tick(level.getGameTime());
        }
        cascadeBudget = CASCADE_PARTICLES;
        field.relax(spill);
    }

    /**
     * Lets the litter of a chunk rot from the game time of its last decay up to {@code gameTime} (for a chunk that was
     * unloaded or never visited in between). Loaded chunks rot on their own every few seconds. Returns how many leaves
     * rotted away.
     */
    public int decay(LitterChunk chunk, long gameTime) {
        return decay.catchUp(chunk, gameTime);
    }

    /** The highest solid surface at or below y within {@code depth} blocks; NaN if none or water comes first. */
    public double groundBelow(double x, double y, double z, int depth) {
        return terrain.groundBelow(x, y, z, depth);
    }

    /** Top of the collision box containing the point, or NaN when the point is free. Foliage is never solid. */
    public double solidTop(double x, double y, double z) {
        return terrain.solidTop(x, y, z);
    }

    /** Lets floating leaves ride the waves another mod draws on the water ({@link WaterWaves#NONE}: flat water). */
    public void setWaves(WaterWaves waves) {
        this.waves = waves;
    }

    /** Lets the leaves blow with another mod's world wind ({@link WindSource#NONE}: the simulation's own wind). */
    public void setWindSource(WindSource source) {
        wind.setSource(source);
    }

    /** Where the leaves take their light from ({@link LightReader#LEVEL}: the light stored in the level). */
    public void setLightReader(LightReader reader) {
        terrain.light = reader;
    }

    /** Points the simulation at a level without ticking (for seeding before the first tick). */
    public void setLevel(Level level) {
        this.level = level;
        terrain.level = level;
    }

    /**
     * Turn on around work that asks for many leaves of the litter at once while the level cannot change (building
     * meshes), and off right after it: blocks and light are then looked up only once.
     */
    public void rememberBlocks(boolean on) {
        terrain.remember(on);
    }

    /** Packed light coordinates at a position (block light in bits 4..7, sky light in bits 20..23). */
    public int lightAt(double x, double y, double z) {
        return terrain.lightAt(x, y, z);
    }

    // ------------------------------------------------------------------------------------------------------------
    // Spawning
    // ------------------------------------------------------------------------------------------------------------

    /**
     * Adds a falling leaf.
     *
     * @param natural whether it fell off a tree on its own: such leaves only thicken the litter up to the natural
     *                carpet depth, so the forest floor does not grow forever
     * @return the leaf index, or -1 if the pool is full
     */
    public int spawn(double x, double y, double z, float vx, float vy, float vz, int color, int baseColor, LeafShape shape, int sprite,
            float size, boolean natural) {
        return spawn(x, y, z, vx, vy, vz, color, baseColor, shape.ordinal(), sprite, size, natural);
    }

    /**
     * Adds a falling leaf of a kind of tree ({@link TreeKinds}).
     *
     * @return the leaf index, or -1 if the pool is full
     */
    public int spawn(double x, double y, double z, float vx, float vy, float vz, int color, int baseColor, int kind, int sprite,
            float size, boolean natural) {
        int i = pool.allocate();
        if (i < 0) {
            return -1;
        }
        initLeaf(i, x, y, z, color, baseColor, kind, sprite, size);
        pool.yaw[i] = random.next() * Mth.TWO_PI;
        pool.pitch[i] = (random.next() - 0.5F) * 1.2F;
        pool.roll[i] = (random.next() - 0.5F) * 1.2F;
        pool.savePrevious(i);
        pool.spinYaw[i] = (random.next() - 0.5F) * 0.12F;
        pool.vx[i] = vx;
        pool.vy[i] = vy;
        pool.vz[i] = vz;
        pool.flags[i] = natural ? LeafPool.FLAG_NATURAL : 0;
        // Leaves that do not glide drop without autorotating.
        if (random.next() < TUMBLER_SHARE * Math.min(1.0F, TreeKinds.profile(kind).glide)) {
            pool.flags[i] |= LeafPool.FLAG_TUMBLER;
            pool.spinPitch[i] = (random.next() < 0.5F ? -1.0F : 1.0F) * (0.25F + random.next() * 0.2F);
        }
        pool.state[i] = LeafPool.FALLING;
        return i;
    }

    /** Lifts the top leaf of a litter cell into the air (or onto the ground, sliding) exactly where it lay. */
    private int release(int cellX, int cellZ, byte state, float vx, float vy, float vz) {
        if (pool.free() == 0 || !field.take(cellX, cellZ, pose)) {
            return -1;
        }
        int i = pool.allocate();
        initLeaf(i, pose.x, pose.y, pose.z, pose.color, pose.baseColor, pose.shape, pose.sprite, pose.size);
        pool.yaw[i] = pose.yaw;
        pool.pitch[i] = pose.pitch;
        pool.roll[i] = pose.roll;
        pool.savePrevious(i);
        pool.vx[i] = vx;
        pool.vy[i] = vy;
        pool.vz[i] = vz;
        pool.ground[i] = pose.y;
        pool.flags[i] = 0;
        pool.state[i] = state;
        if (state != LeafPool.DYING && level != null && underwater(pose.x, pose.y + 0.05, pose.z)) {
            pool.state[i] = LeafPool.SINKING;
            pool.vx[i] *= 0.3F;
            pool.vy[i] *= 0.3F;
            pool.vz[i] *= 0.3F;
        }
        return i;
    }

    private void initLeaf(int i, double x, double y, double z, int color, int baseColor, int shape, int sprite, float size) {
        pool.x[i] = x;
        pool.y[i] = y;
        pool.z[i] = z;
        pool.spinYaw[i] = 0.0F;
        pool.spinPitch[i] = 0.0F;
        pool.spinRoll[i] = 0.0F;
        pool.phase[i] = random.next() * Mth.TWO_PI;
        float glide = random.next();
        pool.freq[i] = 0.2F - glide * 0.12F + random.next() * 0.03F;
        pool.sway[i] = (0.025F + glide * glide * 0.075F) * TreeKinds.profile(shape).glide;
        pool.swayDir[i] = random.next() * Mth.TWO_PI;
        pool.size[i] = size;
        pool.auxA[i] = 0.0F;
        pool.auxB[i] = 0.0F;
        pool.ground[i] = y;
        pool.color[i] = color;
        pool.baseColor[i] = baseColor;
        pool.shape[i] = (short) shape;
        pool.sprite[i] = (byte) sprite;
        pool.light[i] = level != null ? terrain.lightAt(x, y + 0.1, z) : 0xF000F0;
        pool.shadow[i] = Float.NaN;
        pool.age[i] = 0;
        pool.life[i] = 0;
        pool.lift[i] = 0.0F;
        pool.prevLift[i] = 0.0F;
    }

    private boolean underwater(double x, double y, double z) {
        BlockPos.MutableBlockPos cursor = terrain.cursor();
        cursor.set(Mth.floor(x), Mth.floor(y), Mth.floor(z));
        return level.getFluidState(cursor).is(FluidTags.WATER);
    }

    /** Removes every moving leaf and all litter in memory. */
    public void clear() {
        for (int i = 0, highWater = pool.highWater(); i < highWater; i++) {
            if (pool.state[i] != LeafPool.FREE) {
                pool.release(i);
            }
        }
        shockwaves.clear();
        growingPiles.clear();
        field.clear();
        wind.reset();
    }

    private void startDying(int i) {
        pool.state[i] = LeafPool.DYING;
        pool.life[i] = DYING_TICKS;
        pool.vx[i] = 0.0F;
        pool.vy[i] = 0.0F;
        pool.vz[i] = 0.0F;
    }

    // ------------------------------------------------------------------------------------------------------------
    // Falling
    // ------------------------------------------------------------------------------------------------------------

    private void tickFalling(int i) {
        if (++pool.age[i] > MAX_AIR_TICKS) {
            pool.release(i);
            return;
        }
        if ((pool.flags[i] & LeafPool.FLAG_SETTLING) != 0) {
            settle(i);
            return;
        }
        double x = pool.x[i];
        double y = pool.y[i];
        double z = pool.z[i];
        BlockPos.MutableBlockPos cursor = terrain.cursor();
        cursor.set(Mth.floor(x), Mth.floor(y), Mth.floor(z));
        if (!level.isLoaded(cursor)) {
            pool.release(i);
            return;
        }
        BlockState here = level.getBlockState(cursor);
        if (waves != WaterWaves.NONE && here.isAir() && landOnWave(i, x, y, z)) {
            return;
        }
        boolean foliage = here.is(BlockTags.LEAVES);
        if (!foliage && !here.isAir()) {
            FluidState fluid = here.getFluidState();
            if (!fluid.isEmpty()) {
                if (fluid.is(FluidTags.LAVA)) {
                    listener.onBurn(x, y, z);
                    pool.release(i);
                    return;
                }
                if (fluid.is(FluidTags.WATER)) {
                    double surface = cursor.getY() + fluid.getHeight(level, cursor);
                    if (y <= surface) {
                        startFloating(i, surface);
                        return;
                    }
                }
            }
            // A block appeared around the leaf (placed, or a piston): put the leaf on top of it.
            double top = terrain.topAt(here, x, y, z);
            if (!Double.isNaN(top)) {
                pool.y[i] = top;
                land(i, top);
                return;
            }
        }

        // Aerodynamics: the leaf is dragged towards the local air velocity (wind, whirlwinds and its own flutter), with
        // drag that depends on whether it currently faces the air broadside or edge-on.
        wind.sample(x, y, z, air);
        float phase = pool.phase[i] += pool.freq[i];
        float cos = Mth.cos(phase);
        float sin = Mth.sin(phase);
        float swayDir = pool.swayDir[i] += (random.next() - 0.5F) * 0.06F;
        boolean tumbler = (pool.flags[i] & LeafPool.FLAG_TUMBLER) != 0;
        TreeProfile profile = TreeKinds.profile(pool.shape[i]);
        float ownX;
        float ownZ;
        if (tumbler) {
            // Autorotation: a leaf spinning about its long axis gets lift across that axis and glides sideways.
            float glide = 0.03F * profile.glide * Math.signum(pool.spinPitch[i]);
            ownX = Mth.sin(pool.yaw[i]) * glide;
            ownZ = Mth.cos(pool.yaw[i]) * glide;
            // Edge-on most of the time: no broadside stall, a steadier and faster descent.
            sin = 0.45F;
        } else {
            float sway = pool.sway[i] * cos;
            ownX = Mth.cos(swayDir) * sway;
            ownZ = Mth.sin(swayDir) * sway;
        }
        float relX = air[0] + ownX - pool.vx[i];
        float relY = air[1] - pool.vy[i];
        float relZ = air[2] + ownZ - pool.vz[i];
        float rel = Mth.sqrt(relX * relX + relY * relY + relZ * relZ);
        float quadratic = (1.0F + QUADRATIC_DRAG * rel) * (foliage ? FOLIAGE_DRAG : 1.0F);
        // Heavier leaves take longer to follow the air: they fall faster and drift less. Gliding leaves stall more.
        float dragH = Math.min(0.6F, DRAG_HORIZONTAL * quadratic / profile.weight);
        float dragV = Math.min(0.6F, DRAG_VERTICAL * (0.55F + 0.9F * sin * sin) * quadratic * (0.75F + 0.25F * profile.glide)
                / profile.weight);
        pool.vx[i] += relX * dragH;
        pool.vz[i] += relZ * dragH;
        pool.vy[i] += relY * dragV - GRAVITY - wind.rain() * RAIN_PUSH;
        clampSpeed(i);

        // Orientation: a springy pull towards the flutter pose (tilted into the swing), weakened while the leaf is
        // tumbling fast. Both faces of a leaf are equivalent, hence the half-turn wrap.
        float tumble = Math.min(1.0F, rel * 5.0F);
        if (tumbler) {
            // Keep spinning about the long axis at the leaf's own rate; the roll stays level.
            float rate = Math.signum(pool.spinPitch[i] == 0.0F ? 1.0F : pool.spinPitch[i]) * (0.3F + (i & 7) * 0.025F);
            pool.spinPitch[i] += (rate - pool.spinPitch[i]) * 0.05F;
            pool.spinRoll[i] = (pool.spinRoll[i] + wrapHalfTurn(-pool.roll[i]) * 0.05F) * 0.9F;
        } else {
            float spring = 0.07F * (1.0F - 0.9F * tumble);
            float damping = 0.85F + 0.12F * tumble;
            float tilt = 0.65F * Mth.sin(phase);
            float relDir = swayDir - pool.yaw[i];
            pool.spinPitch[i] = (pool.spinPitch[i] + wrapHalfTurn(tilt * Mth.cos(relDir) - pool.pitch[i]) * spring) * damping;
            pool.spinRoll[i] = (pool.spinRoll[i] + wrapHalfTurn(tilt * Mth.sin(relDir) - pool.roll[i]) * spring) * damping;
        }
        pool.spinYaw[i] = pool.spinYaw[i] * 0.985F + (air[0] * pool.vz[i] - air[2] * pool.vx[i]) * 0.5F;
        pool.pitch[i] += pool.spinPitch[i];
        pool.roll[i] += pool.spinRoll[i];
        pool.yaw[i] += pool.spinYaw[i];

        move(i);
        if (pool.state[i] == LeafPool.FALLING && ((i + tick) & 3) == 0) {
            pool.light[i] = terrain.lightAt(pool.x[i], pool.y[i], pool.z[i]);
        }
        if (pool.state[i] == LeafPool.FALLING) {
            pool.shadow[i] = shadowBelow(i, pool.x[i], pool.y[i], pool.z[i], pool.size[i]);
        }
    }

    /** The sun's direction for the shadows of falling leaves, from the time of day; no sun without a sky. */
    private void updateSun(Level level) {
        if (level == null || !level.dimensionType().hasSkyLight() || level.dimensionType().hasFixedTime()) {
            sunX = 0.0;
            sunY = -1.0;
            return;
        }
        // The sun's angle as the sky draws it (0 = noon), an environment attribute since 1.21.11.
        double angle = level.environmentAttributes().getValue(EnvironmentAttributes.SUN_ANGLE, new Vec3(cameraX, cameraY, cameraZ))
                * Mth.DEG_TO_RAD;
        // The sky's rotation as shader packs (Iris) place the sun: Ry(-90) Rz(sunPathRotation) Rx(angle) of straight up.
        double tilt = sunPathRotation * Mth.DEG_TO_RAD;
        sunX = -Math.sin(angle);
        sunY = Math.cos(angle) * Math.cos(tilt);
        sunZ = -Math.cos(angle) * Math.sin(tilt);
        double up = Math.max(SHADOW_MIN_SUN, sunY);
        slopeX = sunX / up;
        slopeZ = sunZ / up;
        double length = Math.sqrt(slopeX * slopeX + slopeZ * slopeZ);
        if (length > SHADOW_MAX_SLOPE) {
            slopeX *= SHADOW_MAX_SLOPE / length;
            slopeZ *= SHADOW_MAX_SLOPE / length;
        }
    }

    public void setGroundShadows(boolean on) {
        groundShadows = on;
    }

    /**
     * Tilts the sun's path towards the south by this many degrees, as the active shader pack does
     * ({@code sunPathRotation}; 0 without one), so the leaves' shadows fall the way the pack's shadows do.
     */
    public void setSunPathRotation(float degrees) {
        sunPathRotation = Float.isFinite(degrees) ? degrees : 0.0F;
    }

    /** Direction to the sun, X part (east is +X); see {@link #sunY()}. */
    public double sunX() {
        return sunX;
    }

    /** Direction to the sun, Y part: 1 at noon, 0 at sunrise and sunset, negative at night. */
    public double sunY() {
        return sunY;
    }

    /**
     * How far a shadow moves along X per block of height: sun x / sun y, the sideways shift never more than
     * {@link #SHADOW_MAX_SLOPE} (as if the sun stood at least ~22 degrees high) - lower down the shadows of leaves
     * stretched into long streaks.
     */
    public double sunSlope() {
        return slopeX;
    }

    /** Like {@link #sunSlope()} along Z: nonzero only when a shader pack tilts the sun's path. */
    public double sunSlopeZ() {
        return slopeZ;
    }

    /**
     * Height of the surface a falling leaf near the camera casts its shadow on: where the sunbeam through the leaf
     * meets the ground, or the leaf litter as it is drawn on it. Looked up every tick, so the shadow stays on the ground
     * as the leaf drifts over steps. NaN farther away from the camera than {@link #SHADOW_RANGE}, with the sun too low,
     * and over an edge (the surface is not level under the whole leaf): a shadow there would hang in the air over the
     * lower side.
     */
    private float shadowBelow(int i, double x, double y, double z, float half) {
        double dx = x - cameraX;
        double dz = z - cameraZ;
        if (!settings.shadows || !groundShadows || sunY < SHADOW_MIN_SUN || dx * dx + dz * dz > SHADOW_RANGE * SHADOW_RANGE) {
            return Float.NaN;
        }
        double below = surfaceBelow(x, y, z);
        if (Double.isNaN(below)) {
            return Float.NaN;
        }
        double height = y - below;
        if (height * Math.sqrt(1.0 + slopeX * slopeX + slopeZ * slopeZ) > SHADOW_MAX_BEAM) {
            return Float.NaN;
        }
        // Along the sunbeam: the shadow lands this far to the side of the leaf (away from the sun).
        double sx = x - slopeX * height;
        double sz = z - slopeZ * height;
        double surface = surfaceBelow(sx, y, sz);
        if (Double.isNaN(surface)) {
            return Float.NaN;
        }
        for (int k = 0; k < 4; k++) {
            double around = surfaceBelow(sx + (k == 0 ? half : k == 1 ? -half : 0.0), y, sz + (k == 2 ? half : k == 3 ? -half : 0.0));
            if (Double.isNaN(around) || Math.abs(around - surface) > SHADOW_LEVEL) {
                return Float.NaN;
            }
        }
        pool.shadowSunlit[i] = terrain.canSeeSky(sx, surface + 0.5, sz);
        return (float) surface;
    }

    /** The ground below a point, or the top of the leaf litter on it where the renderer draws it. */
    private double surfaceBelow(double x, double y, double z) {
        double ground = terrain.groundBelow(x, y, z, SHADOW_DEPTH);
        if (Double.isNaN(ground)) {
            return Double.NaN;
        }
        int cellX = LitterField.cell(x);
        int cellZ = LitterField.cell(z);
        LitterChunk chunk = field.chunkAtCell(cellX, cellZ);
        if (chunk == null) {
            return ground;
        }
        int i = LitterField.index(cellX, cellZ);
        int n = chunk.count[i];
        if (n == 0 || Math.abs(chunk.base[i] - ground) > LitterField.SAME_LEVEL) {
            return ground;
        }
        double top = chunk.base[i] + n * LitterField.LAYER;
        return n >= LitterField.SURFACE_MIN ? top - LitterField.SURFACE_DROP : chunk.base[i];
    }

    /** Moves a falling leaf by its velocity in sub-steps short enough not to tunnel through blocks or piles. */
    private void move(int i) {
        float vx = pool.vx[i];
        float vy = pool.vy[i];
        float vz = pool.vz[i];
        float speed = Math.max(Math.abs(vx), Math.max(Math.abs(vy), Math.abs(vz)));
        int steps = speed > MAX_STEP ? Math.min(5, Mth.ceil(speed / MAX_STEP)) : 1;
        float sx = vx / steps;
        float sy = vy / steps;
        float sz = vz / steps;
        double x = pool.x[i];
        double y = pool.y[i];
        double z = pool.z[i];
        for (int step = 0; step < steps; step++) {
            double ny = y + sy;
            double top = terrain.solidTop(x, ny, z);
            double pile = sy < 0.0F ? pileCrossing(x, y, ny, z) : Double.NaN;
            if (!Double.isNaN(pile) && (Double.isNaN(top) || pile >= top)) {
                top = pile;
            }
            if (Double.isNaN(top)) {
                y = ny;
            } else if (sy <= 0.0F) {
                pool.x[i] = x;
                pool.y[i] = top;
                pool.z[i] = z;
                land(i, top);
                return;
            } else {
                pool.vy[i] = 0.0F;
                sy = 0.0F;
            }
            double nx = x + sx;
            if (Double.isNaN(terrain.solidTop(nx, y, z))) {
                x = nx;
            } else {
                pool.vx[i] *= -0.3F;
                sx = 0.0F;
            }
            double nz = z + sz;
            if (Double.isNaN(terrain.solidTop(x, y, nz))) {
                z = nz;
            } else {
                pool.vz[i] *= -0.3F;
                sz = 0.0F;
            }
        }
        pool.x[i] = x;
        pool.y[i] = y;
        pool.z[i] = z;
    }

    /** Top of the litter stack under (x, z) if a leaf moving from {@code from} down to {@code to} passes through it. */
    private double pileCrossing(double x, double from, double to, double z) {
        int cx = LitterField.cell(x);
        int cz = LitterField.cell(z);
        LitterChunk chunk = field.chunkAtCell(cx, cz);
        if (chunk == null) {
            return Double.NaN;
        }
        int c = LitterField.index(cx, cz);
        int n = chunk.count[c];
        if (n == 0) {
            return Double.NaN;
        }
        double top = chunk.base[c] + n * LAYER;
        return top <= from + 1.0E-4 && top >= to ? top : Double.NaN;
    }

    /** Touchdown on a surface: the leaf stops and spends a few ticks turning to its resting tilt. */
    private void land(int i, double surface) {
        pool.vx[i] = 0.0F;
        pool.vy[i] = 0.0F;
        pool.vz[i] = 0.0F;
        pool.ground[i] = surface;
        terrain.keepClear(pool.x[i], surface + 0.006, pool.z[i], pool.size[i], clear);
        pool.x[i] = clear[0];
        pool.y[i] = clear[1];
        pool.z[i] = clear[2];
        pool.flags[i] |= LeafPool.FLAG_SETTLING;
        pool.life[i] = SETTLE_TICKS;
        pool.auxA[i] = 0.0F;
        pool.auxB[i] = 0.0F;
        int cx = LitterField.cell(pool.x[i]);
        int cz = LitterField.cell(pool.z[i]);
        LitterChunk chunk = field.chunkAtCell(cx, cz);
        if (chunk != null) {
            int c = LitterField.index(cx, cz);
            if (chunk.count[c] == 0) {
                chunk.base[c] = (float) surface;
            }
            field.restTilt(chunk, cx, cz, chunk.count[c], pool.yaw[i], pose);
            pool.auxA[i] = pose.pitch;
            pool.auxB[i] = pose.roll;
        }
    }

    private void settle(int i) {
        pool.pitch[i] += wrapHalfTurn(pool.auxA[i] - pool.pitch[i]) * 0.45F;
        pool.roll[i] += wrapHalfTurn(pool.auxB[i] - pool.roll[i]) * 0.45F;
        pool.yaw[i] += pool.spinYaw[i];
        pool.spinYaw[i] *= 0.5F;
        if (--pool.life[i] <= 0) {
            deposit(i);
        }
    }

    /**
     * The leaf comes to rest and joins the litter with its exact pose. On a pile too steep to hold it, it slides
     * down instead; a natural leaf on a full carpet just takes the place of the top leaf.
     */
    private void deposit(int i) {
        int cx = LitterField.cell(pool.x[i]);
        int cz = LitterField.cell(pool.z[i]);
        LitterChunk chunk = field.chunkAtCell(cx, cz);
        if (chunk == null) {
            startDying(i);
            return;
        }
        int c = LitterField.index(cx, cz);
        int n = chunk.count[c];
        double ground = pool.ground[i];
        if (n > 0 && (ground < chunk.base[c] - 0.1 || ground > chunk.base[c] + n * LAYER + 0.5
                || ground > chunk.base[c] + n * LAYER + 0.05 && covered(chunk, cx, cz))) {
            // The cell already holds litter on another level (a fence above a carpet, say): the leaf rolls over into
            // a neighboring cell that can take it.
            if (!shiftToCompatibleCell(i, cx, cz, ground)) {
                startDying(i);
            }
            return;
        }
        double base = n > 0 ? chunk.base[c] : ground;
        // A growing pile block holds its leaves in shape; elsewhere a leaf on too steep a pile slides down.
        boolean filling = chunk.pinned[c] < chunk.pileTarget[c];
        if (!filling && ((n + 1) * LAYER > LitterField.REPOSE + LAYER || n + 1 >= LitterField.MAX_LAYERS)) {
            double newTop = base + (n + 1) * LAYER;
            double lowest = field.lowestNeighbor(cx, cz, newTop, direction);
            if (Math.min(newTop - lowest, (n + 1) * LAYER) > LitterField.REPOSE + LAYER || n + 1 >= LitterField.MAX_LAYERS) {
                slideTowards(i, LitterField.dirX(direction[0]), LitterField.dirZ(direction[0]), 0.05F);
                return;
            }
        }
        float scale = 1.0F / CELL;
        long top = LitterField.encodeTop((float) (pool.x[i] * scale - cx), (float) (pool.z[i] * scale - cz), pool.yaw[i], pool.size[i],
                TreeKinds.profile(pool.shape[i]).variant(pool.sprite[i] & 0xFF));
        if ((pool.flags[i] & LeafPool.FLAG_WET) != 0) {
            pool.color[i] = LeafPalette.scale(pool.color[i], WET_SHADE);
        }
        if ((pool.flags[i] & LeafPool.FLAG_NATURAL) != 0 && n >= settings.carpetDepth && n > 0 && !filling) {
            field.replaceTop(cx, cz, top, pool.color[i]);
        } else {
            field.add(cx, cz, base, pool.baseColor[i], pool.shape[i], top, pool.color[i]);
        }
        pool.release(i);
    }

    /** Whether the litter of a cell lies under a block (a slab or a carpet placed over it). */
    private boolean covered(LitterChunk chunk, int cx, int cz) {
        return !Double.isNaN(terrain.solidTop((cx + 0.5) * CELL, chunk.base[LitterField.index(cx, cz)] + 0.002, (cz + 0.5) * CELL));
    }

    private boolean shiftToCompatibleCell(int i, int cx, int cz, double ground) {
        for (int d = 0; d < 8; d++) {
            int nx = cx + NEIGHBOR_X[d];
            int nz = cz + NEIGHBOR_Z[d];
            LitterChunk chunk = field.chunkAtCell(nx, nz);
            if (chunk == null) {
                continue;
            }
            int c = LitterField.index(nx, nz);
            int n = chunk.count[c];
            boolean fits = n == 0 ? !Double.isNaN(terrain.solidTop((nx + 0.5) * CELL, ground - 0.01, (nz + 0.5) * CELL))
                    : ground >= chunk.base[c] - 0.1 && ground <= chunk.base[c] + n * LAYER + 0.5
                            && !(ground > chunk.base[c] + n * LAYER + 0.05 && covered(chunk, nx, nz));
            if (fits) {
                pool.x[i] = (nx + 0.5) * CELL;
                pool.z[i] = (nz + 0.5) * CELL;
                pool.savePrevious(i);
                deposit(i);
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------------------------------------------------
    // Sliding
    // ------------------------------------------------------------------------------------------------------------

    private void slideTowards(int i, float dirX, float dirZ, float speed) {
        pool.flags[i] &= (byte) ~LeafPool.FLAG_SETTLING;
        pool.state[i] = LeafPool.SLIDING;
        pool.age[i] = 0;
        pool.vx[i] = dirX * speed + (random.next() - 0.5F) * 0.02F;
        pool.vy[i] = 0.0F;
        pool.vz[i] = dirZ * speed + (random.next() - 0.5F) * 0.02F;
    }

    /**
     * A leaf skidding over the ground: friction slows it, the wind pushes it (only under the open sky), it tumbles
     * over now and then, stops against walls and piles, drops off edges and is lifted by whirlwind updrafts.
     */
    private void tickSliding(int i) {
        double x = pool.x[i];
        double y = pool.y[i];
        double z = pool.z[i];
        if (++pool.age[i] > MAX_SLIDE_TICKS) {
            land(i, pool.ground[i]);
            pool.state[i] = LeafPool.FALLING;
            return;
        }
        if ((pool.age[i] & 15) == 1) {
            boolean exposed = terrain.canSeeSky(x, y + 0.5, z);
            pool.flags[i] = (byte) (exposed ? pool.flags[i] | LeafPool.FLAG_EXPOSED : pool.flags[i] & ~LeafPool.FLAG_EXPOSED);
        }
        boolean exposed = (pool.flags[i] & LeafPool.FLAG_EXPOSED) != 0;
        wind.sample(x, y + 0.2, z, air);
        if (exposed && air[1] > 0.03F) {
            pool.state[i] = LeafPool.FALLING;
            pool.vy[i] = air[1] * 0.8F;
            return;
        }
        float exposure = exposed ? 1.0F : 0.15F;
        pool.vx[i] += (air[0] * exposure - pool.vx[i]) * 0.05F;
        pool.vz[i] += (air[2] * exposure - pool.vz[i]) * 0.05F;
        pool.vx[i] *= GROUND_FRICTION;
        pool.vz[i] *= GROUND_FRICTION;

        double nx = x + pool.vx[i];
        if (Double.isNaN(terrain.solidTop(nx, y + 0.08, z))) {
            x = nx;
        } else {
            pool.vx[i] *= -0.2F;
        }
        double nz = z + pool.vz[i];
        if (Double.isNaN(terrain.solidTop(x, y + 0.08, nz))) {
            z = nz;
        } else {
            pool.vz[i] *= -0.2F;
        }
        double ground = groundAt(x, y, z);
        if (Double.isNaN(ground) || ground < y - 0.3) {
            pool.x[i] = x;
            pool.z[i] = z;
            pool.state[i] = LeafPool.FALLING;
            pool.vy[i] = 0.0F;
            return;
        }
        if (ground > y + 0.26) {
            // A pile or a step in the way: the leaf stops against it.
            x = pool.x[i];
            z = pool.z[i];
            pool.vx[i] *= -0.2F;
            pool.vz[i] *= -0.2F;
            ground = pool.ground[i];
        }
        terrain.keepClear(x, ground + 0.006, z, pool.size[i], clear);
        pool.x[i] = clear[0];
        pool.y[i] = clear[1];
        pool.z[i] = clear[2];
        pool.ground[i] = ground;

        float speed = Mth.sqrt(pool.vx[i] * pool.vx[i] + pool.vz[i] * pool.vz[i]);
        pool.spinYaw[i] = pool.spinYaw[i] * 0.85F + (random.next() - 0.5F) * speed * 0.8F;
        if (speed > 0.05F && random.next() < speed * 0.6F) {
            pool.spinRoll[i] += (random.next() < 0.5F ? -1.0F : 1.0F) * (0.6F + random.next() * 0.5F);
        }
        pool.spinRoll[i] *= 0.75F;
        pool.yaw[i] += pool.spinYaw[i];
        pool.roll[i] += pool.spinRoll[i] + wrapHalfTurn(-pool.roll[i]) * 0.2F;
        pool.pitch[i] += wrapHalfTurn(-pool.pitch[i]) * 0.2F + (random.next() - 0.5F) * speed * 0.3F;
        if (((i + tick) & 3) == 0) {
            pool.light[i] = terrain.lightAt(x, ground + 0.1, z);
        }
        if (speed < 0.006F && Math.abs(pool.spinRoll[i]) < 0.02F) {
            pool.state[i] = LeafPool.FALLING;
            land(i, ground);
        }
    }

    /** The surface a sliding leaf rests on at (x, z) near height y: a litter stack or the ground. */
    private double groundAt(double x, double y, double z) {
        int cx = LitterField.cell(x);
        int cz = LitterField.cell(z);
        LitterChunk chunk = field.chunkAtCell(cx, cz);
        if (chunk != null) {
            int c = LitterField.index(cx, cz);
            int n = chunk.count[c];
            if (n > 0 && chunk.base[c] >= y - 0.6 && chunk.base[c] <= y + 0.3) {
                return chunk.base[c] + n * LAYER;
            }
        }
        return terrain.groundBelow(x, y + 0.25, z, 1);
    }

    // ------------------------------------------------------------------------------------------------------------
    // Floating
    // ------------------------------------------------------------------------------------------------------------

    /**
     * A leaf coming down over water that is drawn above the still water level (another mod's wave crest, a shader
     * pack's swaying water) lands on the drawn surface, where it is seen to touch the water, instead of passing into it
     * down to the still water level.
     */
    private boolean landOnWave(int i, double x, double y, double z) {
        float lift = waves.lift(x, z);
        if (!(lift > 0.0F)) {
            return false;
        }
        waveProbe.set(Mth.floor(x), Mth.floor(y) - 1, Mth.floor(z));
        FluidState fluid = level.getFluidState(waveProbe);
        if (!fluid.is(FluidTags.WATER)) {
            return false;
        }
        double surface = waveProbe.getY() + fluid.getHeight(level, waveProbe);
        if (y > surface + lift) {
            return false;
        }
        startFloating(i, surface);
        // Simulated on the still water from now on, drawn where it touched the crest.
        pool.lift[i] = (float) (y - pool.y[i]);
        return true;
    }

    private void startFloating(int i, double surface) {
        pool.state[i] = LeafPool.FLOATING;
        pool.y[i] = surface + 0.015;
        pool.vx[i] *= 0.3F;
        pool.vy[i] = 0.0F;
        pool.vz[i] *= 0.3F;
        pool.spinYaw[i] = (random.next() - 0.5F) * 0.03F;
        // The water stops its tumbling: no spin left over for when it sinks.
        pool.spinPitch[i] = 0.0F;
        pool.spinRoll[i] = 0.0F;
        pool.auxA[i] = 0.0F;
        pool.auxB[i] = 0.0F;
        pool.age[i] = 0;
        // Ticks until it is soaked through and sinks.
        pool.life[i] = 20 * 60 + (int) (random.next() * 20 * 90);
    }

    /** Height of the water surface waves at a point: coherent ripples that travel with time, rougher in wind. */
    private float wave(double x, double z) {
        float t = tick;
        float amplitude = 0.012F * (1.0F + 3.0F * Math.min(0.2F, wind.speed(x, 63.0, z)) / 0.2F);
        return amplitude * (Mth.sin(t * 0.08F + (float) (x * 0.9 + z * 0.6)) + 0.5F * Mth.sin(t * 0.13F + (float) (z * 1.1 - x * 0.5)));
    }

    /**
     * A leaf on water. Wet leaves stick to the surface: they lie flat on it and ride its ripples, the current carries
     * them (down slopes of flowing water and over waterfalls), turns them along the flow and spins them where the flow
     * swirls. Like any small floating things they are drawn to each other and to banks (the meniscus effect), so they
     * gather into rafts and lines along the shore. Water pouring onto a leaf pushes it under. Slowly it soaks (faster
     * in rain) and sinks.
     */
    private void tickFloating(int i) {
        pool.age[i] += 1 + (int) (wind.rain() * 2.0F);
        if (pool.age[i] >= pool.life[i]) {
            startSinking(i);
            return;
        }
        double x = pool.x[i];
        double z = pool.z[i];
        BlockPos.MutableBlockPos cursor = terrain.cursor();
        cursor.set(Mth.floor(x), Mth.floor(pool.y[i] - 0.05), Mth.floor(z));
        FluidState fluid = level.getFluidState(cursor);
        if (!fluid.is(FluidTags.WATER)) {
            pool.state[i] = LeafPool.FALLING;
            return;
        }
        if (fluid.hasProperty(FlowingFluid.FALLING) && fluid.getValue(FlowingFluid.FALLING)) {
            // In a waterfall: carried down with the water, tumbling.
            pool.y[i] -= 0.3;
            pool.lift[i] -= Mth.clamp(pool.lift[i], -WAVE_CATCH_UP, WAVE_CATCH_UP);
            pool.vx[i] *= 0.8F;
            pool.vz[i] *= 0.8F;
            pool.x[i] += pool.vx[i];
            pool.z[i] += pool.vz[i];
            pool.spinPitch[i] = (random.next() - 0.5F) * 0.5F;
            pool.pitch[i] += pool.spinPitch[i];
            pool.roll[i] += (random.next() - 0.5F) * 0.4F;
            return;
        }
        int surfaceBlock = cursor.getY();
        double surface = surfaceBlock + fluid.getHeight(level, cursor);
        if (level.getFluidState(cursor.set(Mth.floor(x), surfaceBlock + 1, Mth.floor(z))).is(FluidTags.WATER)) {
            // Water pours onto it: pushed under, soaked at once.
            startSinking(i);
            pool.vy[i] = -0.06F;
            pool.spinYaw[i] = (random.next() - 0.5F) * 0.6F;
            return;
        }
        cursor.set(Mth.floor(x), surfaceBlock, Mth.floor(z));
        if (((i + tick) % 10) == 0) {
            Vec3 flow = fluid.getFlow(level, cursor);
            pool.auxA[i] = (float) flow.x * 0.07F;
            pool.auxB[i] = (float) flow.z * 0.07F;
            // Curl of the current from the flow one block east and south: where it bends, it swirls.
            Vec3 east = flowAt(cursor.getX() + 1, surfaceBlock, cursor.getZ());
            Vec3 south = flowAt(cursor.getX(), surfaceBlock, cursor.getZ() + 1);
            pool.swirl[i] = (float) ((east.z - flow.z) - (south.x - flow.x));
            pool.light[i] = terrain.lightAt(x, surface + 0.1, z);
        }
        wind.sample(x, surface, z, air);
        float vx = pool.vx[i];
        float vz = pool.vz[i];
        vx += (pool.auxA[i] + air[0] * 0.2F - vx) * 0.12F;
        vz += (pool.auxB[i] + air[2] * 0.2F - vz) * 0.12F;

        // Leaves have a size: touching leaves push each other apart instead of overlapping, and they cling - once they
        // meet they move as one raft. Within a short gap a weak meniscus pull draws them together. A leaf touching a
        // leaf that has come to rest calms down too, so a raft against a bank settles as a still layer.
        float radius = pool.size[i] * LEAF_RADIUS;
        float pushX = 0.0F;
        float pushZ = 0.0F;
        boolean calm = false;
        float reach = radius + floatGrid.maxSize() * LEAF_RADIUS + MENISCUS_RANGE + FLOAT_DRIFT;
        floatGrid.query(x - reach, z - reach, x + reach, z + reach, nearby);
        for (int n = 0; n < nearby.size(); n++) {
            int j = nearby.getInt(n);
            if (j == i || pool.state[j] != LeafPool.FLOATING) {
                continue;
            }
            float dx = (float) (pool.x[j] - x);
            float dz = (float) (pool.z[j] - z);
            float dist = Mth.sqrt(dx * dx + dz * dz);
            if (dist < 1.0E-4F) {
                float angle = random.next() * Mth.TWO_PI;
                dx = Mth.cos(angle) * 1.0E-3F;
                dz = Mth.sin(angle) * 1.0E-3F;
                dist = 1.0E-3F;
            }
            float contact = radius + pool.size[j] * LEAF_RADIUS;
            if (dist < contact) {
                float push = (contact - dist) * 0.5F;
                pushX -= dx / dist * push;
                pushZ -= dz / dist * push;
                vx += (pool.vx[j] - vx) * 0.3F;
                vz += (pool.vz[j] - vz) * 0.3F;
                calm |= pool.vx[j] * pool.vx[j] + pool.vz[j] * pool.vz[j] < STILL_SPEED * STILL_SPEED;
            } else if (dist < contact + MENISCUS_RANGE) {
                float pull = MENISCUS_PULL * (1.0F - (dist - contact) / MENISCUS_RANGE);
                vx += dx / dist * pull;
                vz += dz / dist * pull;
            }
        }
        // Banks: anything that is not open water at this level - a block face or the edge of the water. A faint pull
        // draws the leaf in; once it touches, it stops there (it never climbs out) and keeps its own size off the
        // edge, so leaves line up along banks and fan out in corners.
        double y = surface + 0.012;
        int blockX = Mth.floor(x);
        int blockZ = Mth.floor(z);
        // Most probes and moves stay inside the leaf's own block: checked once, they need no lookups.
        openBlockX = Mth.floor(y) == surfaceBlock && terrain.open(blockX, surfaceBlock, blockZ) ? blockX : Integer.MIN_VALUE;
        openBlockY = surfaceBlock;
        openBlockZ = blockZ;
        for (int side = 0; side < 4; side++) {
            float sx = side == 0 ? 1.0F : side == 1 ? -1.0F : 0.0F;
            float sz = side == 2 ? 1.0F : side == 3 ? -1.0F : 0.0F;
            if (!openWater(x + sx * radius, y, z + sz * radius, surfaceBlock)) {
                calm = true;
                pushX -= sx * 0.01F;
                pushZ -= sz * 0.01F;
                if (vx * sx > 0.0F) {
                    vx = 0.0F;
                }
                if (vz * sz > 0.0F) {
                    vz = 0.0F;
                }
            } else if (!openWater(x + sx * (radius + MENISCUS_RANGE), y, z + sz * (radius + MENISCUS_RANGE), surfaceBlock)) {
                vx += sx * MENISCUS_PULL;
                vz += sz * MENISCUS_PULL;
            }
        }
        if (calm) {
            vx *= 0.6F;
            vz *= 0.6F;
            pool.spinYaw[i] *= 0.5F;
        }
        pool.vx[i] = vx;
        pool.vz[i] = vz;

        // Move along each axis only while the leaf stays on open water.
        double nx = x + pushX + vx;
        if (openWater(nx, y, z, surfaceBlock)) {
            x = nx;
        } else {
            pool.vx[i] = 0.0F;
        }
        double nz = z + pushZ + vz;
        if (openWater(x, y, nz, surfaceBlock)) {
            z = nz;
        } else {
            pool.vz[i] = 0.0F;
        }
        openBlockX = Integer.MIN_VALUE;
        float height = wave(x, z);
        float slopeX = (wave(x + 0.2, z) - height) / 0.2F;
        float slopeZ = (wave(x, z + 0.2) - height) / 0.2F;
        float soak = pool.age[i] / (float) pool.life[i];
        pool.x[i] = x;
        pool.y[i] = y + height - soak * 0.01;
        pool.z[i] = z;
        float waveSlopeX = 0.0F;
        float waveSlopeZ = 0.0F;
        float lift = waves.lift(x, z);
        if (Float.isNaN(lift)) {
            lift = 0.0F;
        } else {
            float east = waves.lift(x + WAVE_PROBE, z);
            float south = waves.lift(x, z + WAVE_PROBE);
            waveSlopeX = Float.isNaN(east) ? 0.0F : (east - lift) / (float) WAVE_PROBE;
            waveSlopeZ = Float.isNaN(south) ? 0.0F : (south - lift) / (float) WAVE_PROBE;
        }
        pool.lift[i] += Mth.clamp(lift - pool.lift[i], -WAVE_CATCH_UP, WAVE_CATCH_UP);

        // Turning: lined up with the current like a weather vane, spun by its swirl, a little jitter.
        float flowSpeed = Mth.sqrt(pool.auxA[i] * pool.auxA[i] + pool.auxB[i] * pool.auxB[i]);
        float vane = 0.0F;
        if (flowSpeed > 0.005F) {
            float along = (float) Mth.atan2(pool.auxB[i], pool.auxA[i]);
            vane = wrapHalfTurn(along - pool.yaw[i]) * 0.02F * Math.min(1.0F, flowSpeed / 0.05F);
        }
        float jitter = calm ? 0.0F : (random.next() - 0.5F) * 0.003F;
        pool.spinYaw[i] = pool.spinYaw[i] * 0.9F + (calm ? 0.0F : pool.swirl[i] * 0.04F + vane) + jitter;
        pool.yaw[i] += pool.spinYaw[i];
        // Flat on the water, following the gentle slope of the ripples (and the waves it rides).
        float sin = Mth.sin(pool.yaw[i]);
        float cos = Mth.cos(pool.yaw[i]);
        float roll = (float) Math.atan(slopeX * cos - slopeZ * sin) * 1.5F
                + (float) Math.atan(waveSlopeX * cos - waveSlopeZ * sin);
        float pitch = (float) -Math.atan(slopeX * sin + slopeZ * cos) * 1.5F
                - (float) Math.atan(waveSlopeX * sin + waveSlopeZ * cos);
        // Wrapped to half turns: a leaf that tumbled all the way down carries turns of pitch and roll, and easing them
        // away one by one would spin it wildly on the water.
        pool.roll[i] += wrapHalfTurn(roll - pool.roll[i]) * 0.4F;
        pool.pitch[i] += wrapHalfTurn(pitch - pool.pitch[i]) * 0.4F;
    }

    /** Whether a floating leaf can be at (x, z): the water reaches up to this surface block there and nothing solid. */
    private boolean openWater(double x, double y, double z, int surfaceBlock) {
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        if (bx == openBlockX && bz == openBlockZ && surfaceBlock == openBlockY) {
            return true;
        }
        BlockPos.MutableBlockPos cursor = terrain.cursor();
        cursor.set(bx, surfaceBlock, bz);
        return level.getFluidState(cursor).is(FluidTags.WATER) && Double.isNaN(terrain.solidTop(x, y, z));
    }

    private Vec3 flowAt(int x, int y, int z) {
        BlockPos.MutableBlockPos cursor = terrain.cursor();
        cursor.set(x, y, z);
        FluidState fluid = level.getFluidState(cursor);
        return fluid.is(FluidTags.WATER) ? fluid.getFlow(level, cursor) : Vec3.ZERO;
    }

    private void startSinking(int i) {
        pool.state[i] = LeafPool.SINKING;
        pool.flags[i] |= LeafPool.FLAG_WET;
        pool.y[i] -= 0.04;
        pool.vy[i] = -0.004F;
        pool.age[i] = 0;
        pool.flags[i] &= (byte) ~LeafPool.FLAG_SETTLING;
    }

    /**
     * A soaked leaf sinking: very slowly, swaying in a lazy pendulum and drifting with the current, until it settles on
     * the bottom and joins the litter there.
     */
    private void tickSinking(int i) {
        if (++pool.age[i] > MAX_AIR_TICKS * 2) {
            startDying(i);
            return;
        }
        if ((pool.flags[i] & LeafPool.FLAG_SETTLING) != 0) {
            settle(i);
            return;
        }
        double x = pool.x[i];
        double z = pool.z[i];
        BlockPos.MutableBlockPos cursor = terrain.cursor();
        cursor.set(Mth.floor(x), Mth.floor(pool.y[i]), Mth.floor(z));
        FluidState fluid = level.getFluidState(cursor);
        if (!fluid.is(FluidTags.WATER)) {
            pool.state[i] = LeafPool.FALLING;
            return;
        }
        if (((i + tick) % 10) == 0) {
            Vec3 flow = fluid.getFlow(level, cursor);
            pool.auxA[i] = (float) flow.x * 0.03F;
            pool.auxB[i] = (float) flow.z * 0.03F;
            pool.light[i] = terrain.lightAt(x, pool.y[i], z);
        }
        float phase = pool.phase[i] += pool.freq[i] * 0.45F;
        float cos = Mth.cos(phase);
        float sin = Mth.sin(phase);
        float sway = pool.sway[i] * 0.35F * cos;
        float targetX = pool.auxA[i] + Mth.cos(pool.swayDir[i]) * sway;
        float targetZ = pool.auxB[i] + Mth.sin(pool.swayDir[i]) * sway;
        float targetY = -0.014F * (0.5F + 0.9F * sin * sin);
        pool.vx[i] += (targetX - pool.vx[i]) * 0.15F;
        pool.vy[i] += (targetY - pool.vy[i]) * 0.15F;
        pool.vz[i] += (targetZ - pool.vz[i]) * 0.15F;
        float tilt = 0.45F * sin;
        float relDir = pool.swayDir[i] - pool.yaw[i];
        pool.spinPitch[i] = (pool.spinPitch[i] + wrapHalfTurn(tilt * Mth.cos(relDir) - pool.pitch[i]) * 0.04F) * 0.85F;
        pool.spinRoll[i] = (pool.spinRoll[i] + wrapHalfTurn(tilt * Mth.sin(relDir) - pool.roll[i]) * 0.04F) * 0.85F;
        pool.spinYaw[i] *= 0.97F;
        pool.pitch[i] += pool.spinPitch[i];
        pool.roll[i] += pool.spinRoll[i];
        pool.yaw[i] += pool.spinYaw[i];
        move(i);
    }

    // ------------------------------------------------------------------------------------------------------------
    // Wind on the litter
    // ------------------------------------------------------------------------------------------------------------

    /**
     * Gusts and squalls pick single leaves off exposed litter: random cells around the camera are probed, so the cost
     * is fixed and the rate follows how much litter there is and how hard the wind blows there.
     */
    private void windOnLitter() {
        if (pool.free() < 64) {
            return;
        }
        float radius = settings.spawnRadius;
        float wetness = 1.0F - 0.75F * wind.rain();
        for (int s = 0; s < WIND_SAMPLES; s++) {
            float angle = random.next() * Mth.TWO_PI;
            float distance = radius * Mth.sqrt(random.next());
            double x = cameraX + Mth.cos(angle) * distance;
            double z = cameraZ + Mth.sin(angle) * distance;
            int cx = LitterField.cell(x);
            int cz = LitterField.cell(z);
            double top = field.top(cx, cz);
            if (Double.isNaN(top)) {
                continue;
            }
            float speed = wind.speed(x, top, z);
            float excess = speed - LIFT_THRESHOLD;
            if (excess <= 0.0F || random.next() >= excess * LIFT_SCALE * wetness || !terrain.canSeeSky(x, top + 0.3, z)
                    || underwater(x, top + 0.05, z)) {
                continue;
            }
            float push = speed * (1.2F + random.next());
            boolean hop = random.next() < 0.35F;
            int i = release(cx, cz, hop ? LeafPool.FALLING : LeafPool.SLIDING, wind.dirX() * push,
                    hop ? 0.03F + random.next() * 0.05F : 0.0F, wind.dirZ() * push);
            if (i >= 0) {
                pool.spinYaw[i] = (random.next() - 0.5F) * 0.4F;
                pool.flags[i] |= LeafPool.FLAG_EXPOSED;
            }
        }
    }

    /** Whirlwinds suck leaves off the ground under them; the wind field then spins them up the column. */
    private void whirlwindsOnLitter() {
        for (Wind.Whirlwind whirlwind : wind.whirlwinds()) {
            float intensity = whirlwind.intensity();
            int lifts = Math.round(4.0F * intensity);
            for (int attempt = 0; attempt < lifts * 3 && lifts > 0; attempt++) {
                float angle = random.next() * Mth.TWO_PI;
                float distance = whirlwind.radius * 1.6F * Mth.sqrt(random.next());
                int cx = LitterField.cell(whirlwind.x + Mth.cos(angle) * distance);
                int cz = LitterField.cell(whirlwind.z + Mth.sin(angle) * distance);
                double top = field.top(cx, cz);
                if (Double.isNaN(top) || Math.abs(top - whirlwind.y) > 1.5) {
                    continue;
                }
                float tangential = whirlwind.strength * 0.4F * whirlwind.spin;
                int i = release(cx, cz, LeafPool.FALLING, -Mth.sin(angle) * tangential, 0.08F + random.next() * 0.08F,
                        Mth.cos(angle) * tangential);
                if (i < 0) {
                    break;
                }
                pool.spinPitch[i] = (random.next() - 0.5F) * 0.6F;
                lifts--;
            }
        }
    }

    /**
     * A leaf sliding down a pile: over a drop-off it always tumbles off as a particle; on a slope some leaves are
     * released too, so a slumping pile is seen trickling down instead of just changing shape.
     */
    private boolean spill(int fromX, int fromZ, int toX, int toZ, boolean edge) {
        if (!edge && (cascadeBudget <= 0 || random.next() > 0.12F)) {
            return false;
        }
        float speed = 0.04F + random.next() * 0.04F;
        int i = release(fromX, fromZ, LeafPool.SLIDING, (toX - fromX) * speed, 0.0F, (toZ - fromZ) * speed);
        if (i < 0) {
            return false;
        }
        cascadeBudget--;
        pool.spinRoll[i] = (random.next() - 0.5F) * 1.2F;
        return true;
    }

    /**
     * Moves the top leaf of a cell to another cell without making it a particle. Fails against walls, over drop-offs
     * and into unloaded chunks.
     */
    private boolean shove(int fromX, int fromZ, int toX, int toZ) {
        if (fromX == toX && fromZ == toZ) {
            return false;
        }
        double fromTop = field.top(fromX, fromZ);
        if (Double.isNaN(fromTop)) {
            return false;
        }
        double target = field.neighborTop(toX, toZ, fromTop + 0.05);
        if (Double.isInfinite(target) || target > fromTop + 0.3 || target < fromTop - 2.0) {
            return false;
        }
        if (field.count(toX, toZ) > 0) {
            target = Double.NaN;
        }
        return field.move(fromX, fromZ, toX, toZ, target);
    }

    // ------------------------------------------------------------------------------------------------------------
    // Disturbances
    // ------------------------------------------------------------------------------------------------------------

    /** Adds velocity to a moving leaf; a sliding leaf with enough lift takes off. */
    private void impulse(int i, float vx, float vy, float vz) {
        byte state = pool.state[i];
        if (state == LeafPool.DYING || state == LeafPool.FREE) {
            return;
        }
        if (state == LeafPool.FLOATING && vy < 0.1F || state == LeafPool.SINKING) {
            pool.vx[i] += vx * 0.6F;
            pool.vz[i] += vz * 0.6F;
            clampSpeed(i);
            return;
        }
        if (state == LeafPool.FLOATING || state == LeafPool.SLIDING && vy > 0.02F) {
            pool.state[i] = LeafPool.FALLING;
            pool.vy[i] = 0.0F;
        }
        pool.flags[i] &= (byte) ~LeafPool.FLAG_SETTLING;
        pool.age[i] = 0;
        pool.vx[i] += vx;
        pool.vy[i] += pool.state[i] == LeafPool.SLIDING ? 0.0F : vy;
        pool.vz[i] += vz;
        clampSpeed(i);
    }

    /**
     * An entity moved by {@code (moveX, moveY, moveZ)} this tick with its feet at {@code (x, y, z)}.
     *
     * <p>Like a body wading through real leaves: everything above the feet inside its outline is pushed away. Most of
     * it is shoved aside and ahead (a trench with banks forms behind it), some leaves skid over the ground, and only
     * a few from the top fly up - more when running. Sneaking over a thin carpet leaves it untouched. Landing from a
     * jump digs a crater and splashes leaves up. Airborne leaves in the way are dragged along.
     *
     * @param landing downward speed at touchdown in blocks per tick, 0 if the entity did not just land
     * @return how many lying leaves were moved
     */
    public int disturb(double x, double y, double z, double moveX, double moveY, double moveZ, float width, float height,
            boolean sneaking, float landing) {
        float strength = settings.entityStrength;
        if (strength <= 0.0F) {
            return 0;
        }
        double horizontal = Math.sqrt(moveX * moveX + moveZ * moveZ);
        float speed = (float) Math.min(horizontal, 1.5) * strength;
        boolean landed = landing > 0.3F;
        if (speed < 0.02F && !landed) {
            return 0;
        }
        float dirX = horizontal > 1.0E-4 ? (float) (moveX / horizontal) : 0.0F;
        float dirZ = horizontal > 1.0E-4 ? (float) (moveZ / horizontal) : 0.0F;
        pushParticles(x, y, z, moveX, moveY, moveZ, dirX, dirZ, speed, width, height, landed ? landing : 0.0F);
        int moved = pushLitter(x, y, z, dirX, dirZ, speed, width, sneaking, landed ? landing * strength : 0.0F);
        if (moved > 0) {
            listener.onRustle(x, y, z, moved, wind.rain() > 0.2F);
        }
        return moved;
    }

    private void pushParticles(double x, double y, double z, double moveX, double moveY, double moveZ, float dirX, float dirZ, float speed,
            float width, float height, float landing) {
        float reach = width * 0.5F + 0.3F + speed * 0.6F + landing * 1.2F;
        grid.query(x - reach, z - reach, x + reach, z + reach, nearby);
        for (int n = 0; n < nearby.size(); n++) {
            int i = nearby.getInt(n);
            byte state = pool.state[i];
            if (state == LeafPool.FREE || state == LeafPool.DYING) {
                continue;
            }
            double dx = pool.x[i] - x;
            double dz = pool.z[i] - z;
            double distSq = dx * dx + dz * dz;
            double dy = pool.y[i] - y;
            if (distSq >= reach * reach || dy < -0.5 || dy > height + 0.3) {
                continue;
            }
            float dist = (float) Math.sqrt(distSq);
            float falloff = 1.0F - dist / reach;
            float outX = dist > 1.0E-3F ? (float) dx / dist : dirX;
            float outZ = dist > 1.0E-3F ? (float) dz / dist : dirZ;
            if (state == LeafPool.FALLING && (pool.flags[i] & LeafPool.FLAG_SETTLING) == 0) {
                float pull = 0.35F * falloff;
                pool.vx[i] += ((float) moveX - pool.vx[i]) * pull + outX * 0.04F * falloff;
                pool.vz[i] += ((float) moveZ - pool.vz[i]) * pull + outZ * 0.04F * falloff;
                pool.vy[i] += (float) moveY * 0.2F * falloff + 0.01F * falloff * random.next() + landing * 0.3F * falloff;
                pool.spinPitch[i] += (random.next() - 0.5F) * speed * falloff;
                pool.spinRoll[i] += (random.next() - 0.5F) * speed * falloff;
                clampSpeed(i);
            } else {
                float push = (speed + landing * 0.4F) * falloff * (0.6F + 0.8F * random.next());
                float lift = random.next() < speed + landing ? push * (0.2F + 0.5F * random.next()) : 0.0F;
                impulse(i, (dirX * 0.7F + outX * 0.6F) * push, lift, (dirZ * 0.7F + outZ * 0.6F) * push);
                pool.spinYaw[i] += (random.next() - 0.5F) * push * 4.0F;
            }
        }
    }

    private int pushLitter(double x, double y, double z, float dirX, float dirZ, float speed, float width, boolean sneaking,
            float landing) {
        boolean landed = landing > 0.0F;
        float body = width * 0.5F + 0.1F;
        float reach = landed ? body + 0.3F + landing * 1.5F : body;
        int budget = Math.min(landed ? PARTICLES_PER_DISTURB * 2 : PARTICLES_PER_DISTURB, pool.free());
        boolean wet = wind.rain() > 0.2F;
        int moved = 0;
        int x0 = LitterField.cell(x - reach);
        int x1 = LitterField.cell(x + reach);
        int z0 = LitterField.cell(z - reach);
        int z1 = LitterField.cell(z + reach);
        for (int cx = x0; cx <= x1; cx++) {
            for (int cz = z0; cz <= z1; cz++) {
                LitterChunk chunk = field.chunkAtCell(cx, cz);
                if (chunk == null) {
                    continue;
                }
                int c = LitterField.index(cx, cz);
                int n = chunk.count[c];
                if (n == 0) {
                    continue;
                }
                double base = chunk.base[c];
                if (base > y + 0.5 || base + n * LAYER < y - 0.05) {
                    continue;
                }
                float dx = (float) ((cx + 0.5) * CELL - x);
                float dz = (float) ((cz + 0.5) * CELL - z);
                float dist = Mth.sqrt(dx * dx + dz * dz);
                if (dist > reach) {
                    continue;
                }
                // The bottom leaves are pressed into the ground under a foot and stay; of the rest only a share is
                // moved per tick - more when running or landing hard. Walking through leaves thins them, it does not
                // sweep the ground clean.
                int keep = Math.max(Math.max(Math.min(n, TRAMPLED), Mth.ceil((y - base) / LAYER)), chunk.pinned[c]);
                int loose = n - keep;
                if (loose <= 0 || !landed && sneaking && n <= 3) {
                    continue;
                }
                float falloff = 1.0F - dist / reach;
                float share = landed ? Math.min(0.75F, landing * 1.2F * (0.4F + falloff))
                        : Math.min(0.7F, 0.12F + speed * 1.6F) * (sneaking ? 0.3F : 1.0F);
                int movable = stochasticRound(loose * share);
                float outX = dist > 1.0E-3F ? dx / dist : dirX;
                float outZ = dist > 1.0E-3F ? dz / dist : dirZ;
                for (int k = 0; k < movable; k++) {
                    float flyChance;
                    if (landed) {
                        flyChance = 0.45F * falloff + 0.1F;
                    } else {
                        flyChance = Math.min(0.6F, 0.06F + speed * 1.4F) * (k < 2 ? 1.0F : 0.25F) * (sneaking ? 0.2F : 1.0F);
                    }
                    if (wet) {
                        flyChance *= 0.5F;
                    }
                    float roll = random.next();
                    if (budget > 0 && roll < flyChance) {
                        float push = landed ? landing * (0.2F + 0.3F * random.next()) : speed * (0.6F + 0.8F * random.next());
                        float up = landed ? landing * (0.35F + 0.55F * random.next()) * (0.5F + falloff)
                                : speed * (0.15F + 0.45F * random.next()) + 0.02F;
                        // Kicked leaves follow the walker; splashed ones go up more than out and land close by.
                        float hx = landed ? outX * push * random.next() : (dirX * 0.9F + outX * 0.3F) * push;
                        float hz = landed ? outZ * push * random.next() : (dirZ * 0.9F + outZ * 0.3F) * push;
                        int i = release(cx, cz, LeafPool.FALLING, hx, up, hz);
                        if (i >= 0) {
                            budget--;
                            spinUp(i, push + up);
                            moved++;
                            continue;
                        }
                    } else if (budget > 0 && roll < flyChance + (k < 3 ? 0.18F : 0.04F)) {
                        float push = (speed + landing * 0.4F) * (0.8F + 0.8F * random.next());
                        int i = release(cx, cz, LeafPool.SLIDING, (dirX * 0.8F + outX * 0.7F) * push, 0.0F,
                                (dirZ * 0.8F + outZ * 0.7F) * push);
                        if (i >= 0) {
                            budget--;
                            pool.spinYaw[i] = (random.next() - 0.5F) * push * 3.0F;
                            moved++;
                            continue;
                        }
                    }
                    // Shoved a short way: mostly outwards and along the motion, often just into the next cell.
                    float distance = 0.2F + random.next() * (landed ? 0.6F : 0.45F);
                    float ahead = landed ? 0.0F : speed * 1.2F * Math.max(0.0F, outX * dirX + outZ * dirZ);
                    float spread = (random.next() - 0.5F) * 0.4F;
                    float px = outX * distance + dirX * ahead - outZ * spread;
                    float pz = outZ * distance + dirZ * ahead + outX * spread;
                    if (shove(cx, cz, LitterField.cell((cx + 0.5) * CELL + px), LitterField.cell((cz + 0.5) * CELL + pz))) {
                        moved++;
                    }
                }
                queueNeighbors(cx, cz);
            }
        }
        return moved;
    }

    /** Rounds up with a probability equal to the fraction, so small shares still move a leaf now and then. */
    private int stochasticRound(float value) {
        int whole = (int) value;
        return whole + (random.next() < value - whole ? 1 : 0);
    }

    private void spinUp(int i, float energy) {
        pool.spinYaw[i] = (random.next() - 0.5F) * energy * 4.0F;
        pool.spinPitch[i] = (random.next() - 0.5F) * energy * 6.0F;
        pool.spinRoll[i] = (random.next() - 0.5F) * energy * 6.0F;
    }

    /**
     * Fire set to the litter (flint and steel, a fire charge): every loose leaf within {@code radius} of the point that
     * lies about its height burns at once. The top leaves of each cell stay a moment as burning particles, charred or
     * glowing, drifting up in the heat while they shrink away; the rest is gone. Leaves of pile blocks stay with them.
     *
     * @return how many leaves burnt
     */
    public int burn(double x, double y, double z, float radius) {
        int reach = Mth.ceil(radius / CELL);
        int centerX = LitterField.cell(x);
        int centerZ = LitterField.cell(z);
        int burnt = 0;
        for (int dz = -reach; dz <= reach; dz++) {
            for (int dx = -reach; dx <= reach; dx++) {
                float distance = Mth.sqrt(dx * dx + dz * dz) * CELL;
                // A ragged edge, not a perfect disc.
                if (distance > radius * (0.85F + 0.15F * random.next())) {
                    continue;
                }
                int cellX = centerX + dx;
                int cellZ = centerZ + dz;
                int loose = field.loose(cellX, cellZ);
                if (loose <= 0 || Math.abs(field.top(cellX, cellZ) - y) > BURN_HEIGHT) {
                    continue;
                }
                double top = field.top(cellX, cellZ);
                listener.onFire((cellX + 0.5) * CELL, top, (cellZ + 0.5) * CELL);
                int shown = Math.min(loose, pool.free() > 64 ? BURNING_PER_CELL : 0);
                for (int n = 0; n < shown; n++) {
                    int i = release(cellX, cellZ, LeafPool.DYING, (random.next() - 0.5F) * 0.01F, 0.008F + random.next() * 0.02F,
                            (random.next() - 0.5F) * 0.01F);
                    if (i < 0) {
                        break;
                    }
                    boolean ember = random.next() < 0.4F;
                    pool.color[i] = ember ? LeafPalette.lerp(pool.color[i], EMBER, 0.85F) : LeafPalette.lerp(pool.color[i], CHAR, 0.7F);
                    if (ember) {
                        // Glowing: lit as if by its own fire.
                        pool.light[i] = 0xF000F0;
                    }
                    pool.life[i] = DYING_TICKS / 2 + (int) (random.next() * (DYING_TICKS / 2));
                    pool.spinYaw[i] = (random.next() - 0.5F) * 0.2F;
                    burnt++;
                }
                for (int n = shown; n < loose && field.take(cellX, cellZ, null); n++) {
                    burnt++;
                }
                field.queueRelax(cellX, cellZ);
            }
        }
        return burnt;
    }

    /**
     * Rakes the litter around a point into a pile at that point: leaves in a ring around it are pulled a bit closer,
     * a few of them skid over the ground visibly. Repeated strokes heap them up until the pile is as steep as leaves
     * allow.
     *
     * @return how many leaves were moved
     */
    public int rake(double x, double y, double z, float radius) {
        int moved = 0;
        int budget = Math.min(10, pool.free());
        int x0 = LitterField.cell(x - radius);
        int x1 = LitterField.cell(x + radius);
        int z0 = LitterField.cell(z - radius);
        int z1 = LitterField.cell(z + radius);
        for (int cx = x0; cx <= x1; cx++) {
            for (int cz = z0; cz <= z1; cz++) {
                LitterChunk chunk = field.chunkAtCell(cx, cz);
                if (chunk == null) {
                    continue;
                }
                int c = LitterField.index(cx, cz);
                int n = chunk.loose(c);
                if (n <= 0 || chunk.base[c] < y - 1.5 || chunk.base[c] > y + 1.0) {
                    continue;
                }
                float dx = (float) ((cx + 0.5) * CELL - x);
                float dz = (float) ((cz + 0.5) * CELL - z);
                float dist = Mth.sqrt(dx * dx + dz * dz);
                if (dist > radius || dist < 0.4F) {
                    continue;
                }
                float inX = -dx / dist;
                float inZ = -dz / dist;
                float step = Math.min(dist - 0.2F, 0.6F + random.next() * 0.4F);
                int take = Math.max(1, Mth.ceil(n * 0.4F));
                for (int k = 0; k < take; k++) {
                    if (budget > 0 && random.next() < 0.15F) {
                        float push = 0.08F + random.next() * 0.08F;
                        int i = release(cx, cz, LeafPool.SLIDING, inX * push, 0.0F, inZ * push);
                        if (i >= 0) {
                            budget--;
                            moved++;
                            continue;
                        }
                    }
                    float spread = (random.next() - 0.5F) * 0.5F;
                    int tx = LitterField.cell((cx + 0.5) * CELL + inX * step - inZ * spread);
                    int tz = LitterField.cell((cz + 0.5) * CELL + inZ * step + inX * spread);
                    if (shove(cx, cz, tx, tz)) {
                        moved++;
                    }
                }
            }
        }
        return moved;
    }

    /**
     * Scoops leaves from the litter around a point into the arms: the top leaves of the nearest stacks, a few of
     * them seen flying to {@code hand}.
     *
     * @return how many leaves were picked up
     */
    public int scoop(double x, double y, double z, float radius, int max, double handX, double handY, double handZ, Armful armful) {
        int taken = 0;
        int flying = Math.min(8, pool.free());
        int centerX = LitterField.cell(x);
        int centerZ = LitterField.cell(z);
        int reach = Mth.ceil(radius / CELL);
        // Rings from the center outwards, so the scoop digs a hollow where you reach in.
        for (int ring = 0; ring <= reach && taken < max && armful.room() > 0; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
                        continue;
                    }
                    int cx = centerX + dx;
                    int cz = centerZ + dz;
                    LitterChunk chunk = field.chunkAtCell(cx, cz);
                    if (chunk == null) {
                        continue;
                    }
                    int c = LitterField.index(cx, cz);
                    if (chunk.loose(c) <= 0 || chunk.base[c] < y - 1.5 || chunk.base[c] > y + 1.0) {
                        continue;
                    }
                    int grab = Math.min(Math.min(chunk.loose(c), Math.max(1, (max - taken) / 4)), armful.room());
                    for (int k = 0; k < grab; k++) {
                        if (flying > 0) {
                            int i = release(cx, cz, LeafPool.DYING, 0.0F, 0.0F, 0.0F);
                            if (i >= 0) {
                                flying--;
                                int ticks = 7;
                                pool.life[i] = ticks;
                                pool.vx[i] = (float) (handX - pool.x[i]) / ticks;
                                pool.vy[i] = (float) (handY - pool.y[i]) / ticks;
                                pool.vz[i] = (float) (handZ - pool.z[i]) / ticks;
                                pool.spinYaw[i] = (random.next() - 0.5F) * 0.8F;
                                armful.add(pool.baseColor[i], pool.shape[i]);
                                taken++;
                                continue;
                            }
                        }
                        field.take(cx, cz, pose);
                        armful.add(pose.baseColor, pose.shape);
                        taken++;
                    }
                    queueNeighbors(cx, cz);
                    if (taken >= max || armful.room() == 0) {
                        return taken;
                    }
                }
            }
        }
        return taken;
    }

    /**
     * Pours leaves from the arms: they leave {@code (x, y, z)} with a velocity along {@code (dirX, dirY, dirZ)} and a
     * little scatter, then fall, flutter, land and pile up like any other leaf.
     *
     * @return how many leaves were poured
     */
    public int pour(double x, double y, double z, float dirX, float dirY, float dirZ, int count, Armful armful) {
        int poured = 0;
        while (poured < count && armful.count() > 0 && pool.free() > 0) {
            int sample = armful.take(random.next());
            int kind = armful.shape(sample);
            TreeProfile profile = TreeKinds.profile(kind);
            int base = armful.color(sample);
            long hash = (long) (random.next() * Integer.MAX_VALUE) << 20 ^ (long) (random.next() * Integer.MAX_VALUE);
            int color = profile.vary(base, hash, profile.agedShare(settings));
            int sprite = profile.sprite(random.next());
            float size = profile.leafSize(settings, random.next());
            float speed = 0.16F + random.next() * 0.08F;
            float jitter = 0.05F;
            spawn(x + (random.next() - 0.5F) * 0.2, y + (random.next() - 0.5F) * 0.1, z + (random.next() - 0.5F) * 0.2,
                    dirX * speed + (random.next() - 0.5F) * jitter, dirY * speed + (random.next() - 0.5F) * jitter,
                    dirZ * speed + (random.next() - 0.5F) * jitter, color, base, kind, sprite, size, false);
            poured++;
        }
        return poured;
    }

    /**
     * A leaf blower runs this tick. The cone of air (also part of the wind field, so it carries leaves already in the
     * air) strips the litter it sweeps over: the top leaves fly or skid ahead while the budget lasts, the rest is
     * pushed forward along the ground, so a blower clears a path and heaps the leaves up where the air dies down.
     */
    public void blow(double x, double y, double z, float dirX, float dirY, float dirZ, float length, float spread, float power) {
        wind.addJet(x, y, z, dirX, dirY, dirZ, length, spread, power);
        float flat = Mth.sqrt(dirX * dirX + dirZ * dirZ);
        float aheadX = flat > 1.0E-3F ? dirX / flat : 0.0F;
        float aheadZ = flat > 1.0E-3F ? dirZ / flat : 0.0F;
        double endX = x + dirX * length;
        double endY = y + dirY * length;
        double endZ = z + dirZ * length;
        double reach = 0.3 + length * spread;
        int budget = Math.min(30, pool.free());
        for (int cx = LitterField.cell(Math.min(x, endX) - reach); cx <= LitterField.cell(Math.max(x, endX) + reach); cx++) {
            for (int cz = LitterField.cell(Math.min(z, endZ) - reach); cz <= LitterField.cell(Math.max(z, endZ) + reach); cz++) {
                LitterChunk chunk = field.chunkAtCell(cx, cz);
                if (chunk == null) {
                    continue;
                }
                int c = LitterField.index(cx, cz);
                int n = chunk.count[c];
                if (n == 0) {
                    continue;
                }
                double top = chunk.base[c] + n * LAYER;
                if (top < Math.min(y, endY) - reach - 0.5 || top > Math.max(y, endY) + reach) {
                    continue;
                }
                // The air hugs the ground: sample a little above the litter.
                float strength = wind.jetStrength((cx + 0.5) * CELL, top + 0.15, (cz + 0.5) * CELL);
                if (strength <= 0.01F) {
                    continue;
                }
                int moves = Math.min(chunk.loose(c), stochasticRound(strength * 7.0F));
                for (int k = 0; k < moves; k++) {
                    if (budget > 0 && random.next() < 0.45F) {
                        boolean fly = random.next() < 0.4F;
                        float push = strength * (1.2F + random.next() * 0.8F);
                        int i = release(cx, cz, fly ? LeafPool.FALLING : LeafPool.SLIDING, dirX * push + (random.next() - 0.5F) * 0.05F,
                                fly ? 0.04F + random.next() * strength * 0.5F : 0.0F, dirZ * push + (random.next() - 0.5F) * 0.05F);
                        if (i >= 0) {
                            budget--;
                            spinUp(i, push);
                            continue;
                        }
                    }
                    float distance = 0.4F + random.next() * (0.6F + strength * 2.0F);
                    float spreadOff = (random.next() - 0.5F) * 0.5F;
                    int tx = LitterField.cell((cx + 0.5) * CELL + aheadX * distance - aheadZ * spreadOff);
                    int tz = LitterField.cell((cz + 0.5) * CELL + aheadZ * distance + aheadX * spreadOff);
                    if (!shove(cx, cz, tx, tz)) {
                        break;
                    }
                }
                queueNeighbors(cx, cz);
            }
        }
    }

    /**
     * A leaf bag sucks this tick: litter in a short cone in front of the mouth and loose leaves near it go into
     * {@code sink}; leaves in the cone are pulled towards the mouth, some fly into it visibly.
     *
     * @return how many leaves were taken
     */
    public int vacuum(double x, double y, double z, float dirX, float dirY, float dirZ, int max, Armful sink) {
        float length = 3.5F;
        float spread = 0.55F;
        int taken = 0;
        int flying = Math.min(6, pool.free());
        grid.query(x - length, z - length, x + length, z + length, nearby);
        for (int n = 0; n < nearby.size() && taken < max; n++) {
            int i = nearby.getInt(n);
            byte state = pool.state[i];
            if (state != LeafPool.FALLING && state != LeafPool.SLIDING && state != LeafPool.FLOATING) {
                continue;
            }
            double ox = pool.x[i] - x;
            double oy = pool.y[i] - y;
            double oz = pool.z[i] - z;
            double distance = Math.sqrt(ox * ox + oy * oy + oz * oz);
            if (distance < 0.5) {
                sink.add(pool.baseColor[i], pool.shape[i]);
                pool.release(i);
                taken++;
                continue;
            }
            double along = ox * dirX + oy * dirY + oz * dirZ;
            double across = Math.sqrt(Math.max(0.0, distance * distance - along * along));
            if (along < 0.0 || along > length + 1.0 || across > 0.5 + along * spread) {
                continue;
            }
            float pull = (float) (0.12 / Math.max(0.5, distance));
            pool.state[i] = LeafPool.FALLING;
            pool.flags[i] &= (byte) ~LeafPool.FLAG_SETTLING;
            pool.vx[i] += (float) (-ox / distance) * pull;
            pool.vy[i] += (float) (-oy / distance) * pull + 0.01F;
            pool.vz[i] += (float) (-oz / distance) * pull;
            clampSpeed(i);
        }
        for (int cx = LitterField.cell(x - length); cx <= LitterField.cell(x + length) && taken < max; cx++) {
            for (int cz = LitterField.cell(z - length); cz <= LitterField.cell(z + length) && taken < max; cz++) {
                LitterChunk chunk = field.chunkAtCell(cx, cz);
                if (chunk == null) {
                    continue;
                }
                int c = LitterField.index(cx, cz);
                int count = chunk.count[c];
                if (count == 0) {
                    continue;
                }
                double ox = (cx + 0.5) * CELL - x;
                double oy = chunk.base[c] + count * LAYER - y;
                double oz = (cz + 0.5) * CELL - z;
                double distance = Math.sqrt(ox * ox + oy * oy + oz * oz);
                double along = ox * dirX + oy * dirY + oz * dirZ;
                double across = Math.sqrt(Math.max(0.0, distance * distance - along * along));
                if (along < 0.0 || along > length || across > 0.5 + along * spread) {
                    continue;
                }
                float strength = (float) ((1.0 - along / length) * (1.0 - across / (0.5 + along * spread)));
                int grab = Math.min(Math.min(chunk.loose(c), max - taken), stochasticRound(strength * 3.0F));
                for (int k = 0; k < grab; k++) {
                    if (flying > 0) {
                        int i = release(cx, cz, LeafPool.DYING, 0.0F, 0.0F, 0.0F);
                        if (i >= 0) {
                            flying--;
                            int ticks = Math.max(3, (int) (distance / 0.35));
                            pool.life[i] = ticks;
                            pool.vx[i] = (float) (x - pool.x[i]) / ticks;
                            pool.vy[i] = (float) (y - pool.y[i]) / ticks;
                            pool.vz[i] = (float) (z - pool.z[i]) / ticks;
                            pool.spinYaw[i] = (random.next() - 0.5F) * 0.9F;
                            sink.add(pool.baseColor[i], pool.shape[i]);
                            taken++;
                            continue;
                        }
                    }
                    field.take(cx, cz, pose);
                    sink.add(pose.baseColor, pose.shape);
                    taken++;
                }
                if (grab > 0) {
                    queueNeighbors(cx, cz);
                }
            }
        }
        return taken;
    }

    /**
     * An autumn bomb bursts: a cloud of leaves flies out in all directions (mostly up and out) and a light shock
     * scatters the litter around.
     */
    public void burst(double x, double y, double z, int leaves, int baseColor, float autumnShare) {
        for (int n = 0; n < leaves && pool.free() > 0; n++) {
            LeafShape shape = random.next() < 0.7F ? LeafShape.BROAD : LeafShape.ROUND;
            long hash = (long) (random.next() * Integer.MAX_VALUE) << 20 ^ (long) (random.next() * Integer.MAX_VALUE);
            int color = LeafPalette.vary(baseColor, hash, autumnShare, shape);
            int sprite = shape.firstSprite + Math.min(shape.variants - 1, (int) (random.next() * shape.variants));
            float size = LeafShape.BASE_SIZE * shape.size * settings.leafSize * (0.8F + random.next() * 0.45F);
            float angle = random.next() * Mth.TWO_PI;
            float up = 0.15F + random.next() * 0.85F;
            float out = Mth.sqrt(1.0F - up * up);
            float speed = 0.25F + random.next() * 0.45F;
            int i = spawn(x + (random.next() - 0.5F) * 0.3, y + 0.2, z + (random.next() - 0.5F) * 0.3, Mth.cos(angle) * out * speed,
                    up * speed, Mth.sin(angle) * out * speed, color, baseColor, shape, sprite, size, false);
            if (i >= 0) {
                spinUp(i, speed);
            }
        }
        explode(x, y, z, 1.0F, true);
    }

    /** Leaves of the litter in a radius around a point, at about that height. */
    public int litterAround(double x, double y, double z, float radius) {
        int sum = 0;
        for (int cx = LitterField.cell(x - radius); cx <= LitterField.cell(x + radius); cx++) {
            for (int cz = LitterField.cell(z - radius); cz <= LitterField.cell(z + radius); cz++) {
                LitterChunk chunk = field.chunkAtCell(cx, cz);
                if (chunk != null) {
                    int c = LitterField.index(cx, cz);
                    if (chunk.count[c] > 0 && Math.abs(chunk.base[c] - y) < 1.5) {
                        sum += chunk.count[c];
                    }
                }
            }
        }
        return sum;
    }

    /**
     * An explosion: a spherical shock front that expands over a few ticks, throws leaves outwards and up and clears
     * the ground; what does not fly lands farther out. Wind charges are weaker but swirl the leaves.
     */
    public void explode(double x, double y, double z, float power, boolean windCharge) {
        float strength = settings.explosionStrength;
        if (strength <= 0.0F || power <= 0.0F) {
            return;
        }
        float swirl = random.next() < 0.5F ? -1.0F : 1.0F;
        // The moving air does most of the work; the shock front only gives the first kick (see Wind.Blast).
        if (windCharge) {
            wind.addBlast(x, y, z, Math.min(8.0F, 2.0F + power * 2.2F), 0.45F * strength, 0.8F * swirl);
        } else {
            wind.addBlast(x, y, z, Math.min(24.0F, power * 3.0F), Math.min(1.0F, 0.35F + 0.08F * power) * strength, 0.15F * swirl);
        }
        if (windCharge) {
            shockwaves.add(new Shockwave(x, y, z, Math.min(8.0F, 2.0F + power * 2.2F), 0.8F * strength, 0.55F, 0.9F, 0.45F * swirl,
                    Math.round(260 * strength)));
        } else {
            shockwaves.add(new Shockwave(x, y, z, Math.min(24.0F, power * 3.0F), Math.min(2.0F, 0.9F + 0.15F * power) * strength,
                    0.45F, 2.5F, 0.08F * swirl, Math.round(Math.min(1500.0F, 200.0F * power) * strength)));
        }
    }

    private void processShockwaves() {
        for (Iterator<Shockwave> it = shockwaves.iterator(); it.hasNext(); ) {
            Shockwave wave = it.next();
            float inner = wave.front;
            float outer = Math.min(wave.radius, inner + wave.speed);
            grid.query(wave.x - outer, wave.z - outer, wave.x + outer, wave.z + outer, nearby);
            for (int n = 0; n < nearby.size(); n++) {
                int i = nearby.getInt(n);
                double dx = pool.x[i] - wave.x;
                double dy = pool.y[i] - wave.y;
                double dz = pool.z[i] - wave.z;
                double distSq = dx * dx + dy * dy + dz * dz;
                if (distSq >= outer * outer || inner > 0.0F && distSq < inner * inner) {
                    continue;
                }
                blast(wave, i, dx, dy, dz, (float) Math.sqrt(distSq));
            }
            blastLitter(wave, inner, outer);
            wave.front = outer;
            if (outer >= wave.radius) {
                it.remove();
            }
        }
    }

    private void blast(Shockwave wave, int i, double dx, double dy, double dz, float dist) {
        float falloff = 1.0F - dist / wave.radius;
        float magnitude = wave.strength * 0.6F * falloff * Mth.sqrt(falloff) * (0.7F + 0.6F * random.next());
        float nx;
        float ny;
        float nz;
        if (dist > 0.05F) {
            nx = (float) dx / dist;
            ny = (float) dy / dist;
            nz = (float) dz / dist;
        } else {
            float angle = random.next() * Mth.TWO_PI;
            nx = Mth.cos(angle) * 0.5F;
            ny = 0.8F;
            nz = Mth.sin(angle) * 0.5F;
        }
        float lift = wave.lift * magnitude * (0.6F + 0.8F * random.next());
        float vy = ny * magnitude * 0.6F + lift;
        if (pool.state[i] == LeafPool.SLIDING) {
            pool.state[i] = LeafPool.FALLING;
        }
        impulse(i, (nx - nz * wave.swirl) * magnitude, vy, (nz + nx * wave.swirl) * magnitude);
        pool.spinYaw[i] += (random.next() - 0.5F) * magnitude * 2.0F;
        pool.spinPitch[i] += (random.next() - 0.5F) * magnitude * 3.0F;
        pool.spinRoll[i] += (random.next() - 0.5F) * magnitude * 3.0F;
    }

    /** The shock front clears the litter it passes: leaves fly while the budget lasts, the rest lands farther out. */
    private void blastLitter(Shockwave wave, float inner, float outer) {
        for (int cx = LitterField.cell(wave.x - outer); cx <= LitterField.cell(wave.x + outer); cx++) {
            for (int cz = LitterField.cell(wave.z - outer); cz <= LitterField.cell(wave.z + outer); cz++) {
                LitterChunk chunk = field.chunkAtCell(cx, cz);
                if (chunk == null) {
                    continue;
                }
                int c = LitterField.index(cx, cz);
                int n = chunk.count[c];
                if (n == 0) {
                    continue;
                }
                double dx = (cx + 0.5) * CELL - wave.x;
                double dy = chunk.base[c] + n * LAYER - wave.y;
                double dz = (cz + 0.5) * CELL - wave.z;
                double distSq = dx * dx + dy * dy + dz * dz;
                if (distSq >= outer * outer || inner > 0.0F && distSq < inner * inner) {
                    continue;
                }
                float dist = (float) Math.sqrt(distSq);
                float falloff = 1.0F - dist / wave.radius;
                int loose = chunk.loose(c);
                int removed = Math.min(loose, stochasticRound(loose * Math.min(0.85F, Mth.sqrt(falloff) * 0.95F)));
                float flat = (float) Math.sqrt(dx * dx + dz * dz);
                float outX = flat > 1.0E-3F ? (float) dx / flat : 1.0F;
                float outZ = flat > 1.0E-3F ? (float) dz / flat : 0.0F;
                for (int k = 0; k < removed; k++) {
                    if (wave.budget > 0 && pool.free() > 0) {
                        int i = release(cx, cz, LeafPool.FALLING, 0.0F, 0.0F, 0.0F);
                        if (i >= 0) {
                            wave.budget--;
                            blast(wave, i, pool.x[i] - wave.x, pool.y[i] - wave.y, pool.z[i] - wave.z, Math.max(0.06F, dist));
                            // Many leaves only hop: little sideways speed, so they come down near where they lay.
                            float keepOut = random.next() < 0.35F ? 0.15F : 0.4F + 0.6F * random.next();
                            pool.vx[i] *= keepOut;
                            pool.vz[i] *= keepOut;
                            continue;
                        }
                    }
                    float throwDistance = (wave.radius - dist) * (0.1F + 0.7F * random.next()) + 0.25F;
                    float spread = (random.next() - 0.5F) * 0.8F;
                    int tx = LitterField.cell((cx + 0.5) * CELL + outX * throwDistance - outZ * spread);
                    int tz = LitterField.cell((cz + 0.5) * CELL + outZ * throwDistance + outX * spread);
                    if (!shove(cx, cz, tx, tz)) {
                        break;
                    }
                }
                queueNeighbors(cx, cz);
            }
        }
    }

    /** The walls of a dent may now be too steep. */
    private void queueNeighbors(int cx, int cz) {
        field.queueRelax(cx + 1, cz);
        field.queueRelax(cx - 1, cz);
        field.queueRelax(cx, cz + 1);
        field.queueRelax(cx, cz - 1);
    }

    /**
     * A block changed. Moving leaves that were settling on it start over (or are smothered by a full block); litter lying on a removed block falls to the
     * ground below (some leaves visibly), litter under a placed block stays under it unless the block is full (then
     * it is smothered), litter that snow covered is gone.
     */
    public void blockChanged(BlockPos pos) {
        double minX = pos.getX() - 0.05;
        double minZ = pos.getZ() - 0.05;
        double maxX = pos.getX() + 1.05;
        double maxZ = pos.getZ() + 1.05;
        grid.query(minX, minZ, maxX, maxZ, nearby);
        for (int n = 0; n < nearby.size(); n++) {
            int i = nearby.getInt(n);
            byte state = pool.state[i];
            if (state == LeafPool.SLIDING || state == LeafPool.FALLING && (pool.flags[i] & LeafPool.FLAG_SETTLING) != 0) {
                double x = pool.x[i];
                double z = pool.z[i];
                if (x >= minX && x <= maxX && z >= minZ && z <= maxZ) {
                    if (level != null && terrain.insideFullBlock(x, pool.y[i] + 0.002, z)) {
                        // A leaf lying where a full block was placed is smothered.
                        pool.release(i);
                        continue;
                    }
                    pool.flags[i] &= (byte) ~LeafPool.FLAG_SETTLING;
                    pool.state[i] = LeafPool.FALLING;
                }
            }
        }
        if (level == null) {
            return;
        }
        int baseX = pos.getX() * 4;
        int baseZ = pos.getZ() * 4;
        for (int a = 0; a < 4; a++) {
            for (int b = 0; b < 4; b++) {
                int cx = baseX + a;
                int cz = baseZ + b;
                LitterChunk chunk = field.chunkAtCell(cx, cz);
                if (chunk == null) {
                    continue;
                }
                int c = LitterField.index(cx, cz);
                if (chunk.count[c] == 0) {
                    continue;
                }
                double base = chunk.base[c];
                if (base < pos.getY() - 0.05 || base > pos.getY() + 1.05) {
                    continue;
                }
                resupport(cx, cz, base);
            }
        }
        // A pile around the block slides into the room it left.
        for (int a = -1; a <= 4; a++) {
            for (int b = -1; b <= 4; b++) {
                field.queueRelax(baseX + a, baseZ + b);
            }
        }
    }

    private void resupport(int cx, int cz, double base) {
        double x = (cx + 0.5) * CELL;
        double z = (cz + 0.5) * CELL;
        if (decay.bury(cx, cz, base)) {
            return;
        }
        if (terrain.insideFullBlock(x, base + 0.002, z)) {
            // Walled in by a full block: the leaves are smothered.
            while (field.take(cx, cz, null)) {
                // Drops the whole stack.
            }
            return;
        }
        if (!Double.isNaN(terrain.solidTop(x, base + 0.002, z)) || !Double.isNaN(terrain.solidTop(x, base - 0.01, z))) {
            // Still supported; under a slab, a carpet or a fence the leaves stay where they are.
            return;
        }
        // Support gone: a few leaves tumble down visibly, the stack drops to the ground below.
        for (int k = 0; k < 6 && field.count(cx, cz) > 0; k++) {
            release(cx, cz, LeafPool.FALLING, (random.next() - 0.5F) * 0.03F, 0.0F, (random.next() - 0.5F) * 0.03F);
        }
        double ground = terrain.groundBelow(x, base - 0.01, z, 8);
        if (Double.isNaN(ground)) {
            for (int k = 0; k < 24 && field.count(cx, cz) > 0; k++) {
                if (release(cx, cz, LeafPool.FALLING, (random.next() - 0.5F) * 0.05F, 0.0F, (random.next() - 0.5F) * 0.05F) < 0) {
                    break;
                }
            }
            while (field.take(cx, cz, null)) {
                // Drops the rest of the stack.
            }
            return;
        }
        if (field.count(cx, cz) > 0) {
            field.setBase(cx, cz, ground);
            field.queueRelax(cx, cz);
        }
    }

    /** A rotting leaf near the camera shrinks away where it lay instead of just vanishing. */
    private boolean crumble(int cellX, int cellZ) {
        double x = (cellX + 0.5) * CELL - cameraX;
        double z = (cellZ + 0.5) * CELL - cameraZ;
        double radius = settings.spawnRadius;
        if (x * x + z * z > radius * radius || pool.free() < 64) {
            return false;
        }
        int i = release(cellX, cellZ, LeafPool.DYING, 0.0F, 0.0F, 0.0F);
        if (i < 0) {
            return false;
        }
        pool.life[i] = DYING_TICKS;
        return true;
    }

    // ------------------------------------------------------------------------------------------------------------
    // Leaf pile blocks: vanilla leaf litter and the leaf piles of other mods
    // ------------------------------------------------------------------------------------------------------------

    /**
     * Sets which blocks are leaf piles (vanilla leaf litter, piles of other mods) and how they are shown. Drawn
     * ({@code draw}), the litter stands in for them: every such block becomes a pinned stack of leaves in each of its
     * cells, which stays as long as the block
     * does, and the block itself is passable. Otherwise they stay blocks that leaves land on. {@code look} colors their
     * leaves.
     */
    public void setPiles(PileBlocks blocks, TreeLeaves look, boolean draw) {
        boolean wasDrawn = drawsPiles();
        terrain.piles = blocks;
        terrain.drawPiles = draw;
        pileLook = look;
        if (wasDrawn && !drawsPiles()) {
            field.unpinAll();
            growingPiles.clear();
        }
    }

    /** Whether leaf pile blocks are drawn as litter. */
    public boolean drawsPiles() {
        return terrain.piles != PileBlocks.NONE && terrain.drawPiles;
    }

    /**
     * Turns every leaf pile in the column of a litter chunk into pinned litter at once (the piles are already there).
     * Returns false if that is not possible yet (the level chunk is not loaded).
     */
    public boolean scanPiles(LitterChunk chunk) {
        if (!drawsPiles() || level == null) {
            return false;
        }
        LevelChunk column = level.getChunkSource().getChunk(chunk.x, chunk.z, false);
        if (column == null) {
            return false;
        }
        PileBlocks blocks = terrain.piles;
        LevelChunkSection[] sections = column.getSections();
        for (int s = 0; s < sections.length; s++) {
            LevelChunkSection section = sections[s];
            if (section.hasOnlyAir() || !section.maybeHas(state -> blocks.layers(state) > 0)) {
                continue;
            }
            int minY = SectionPos.sectionToBlockCoord(column.getSectionYFromSectionIndex(s));
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        int bx = (chunk.x << 4) + x;
                        int bz = (chunk.z << 4) + z;
                        // A pile stacked on a full pile belongs to the column below it.
                        if (blocks.layers(section.getBlockState(x, y, z)) > 0 && pileLayers(bx, minY + y - 1, bz) == 0) {
                            pinPile(bx, minY + y, bz, false, true);
                        }
                    }
                }
            }
        }
        chunk.pilesScanned = true;
        return true;
    }

    /**
     * A leaf pile block appeared, grew, shrank or went away. Its column of pile blocks follows, and so do the edges of
     * the piles next to it. A removed pile throws a few of its leaves up; a shrinking one (rotting away) just loses
     * them. A growing pile fills up with leaves that fall onto it, unless {@code instant} (a pile placed by hand).
     */
    public void pileChanged(BlockPos pos, boolean removed, boolean instant) {
        if (!drawsPiles() || level == null) {
            return;
        }
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        pinPile(x, pileBottom(x, y, z), z, removed, instant);
        pinPile(x + 1, pileBottom(x + 1, y, z), z, false, true);
        pinPile(x - 1, pileBottom(x - 1, y, z), z, false, true);
        pinPile(x, pileBottom(x, y, z + 1), z + 1, false, true);
        pinPile(x, pileBottom(x, y, z - 1), z - 1, false, true);
    }

    /**
     * Pins as many leaves in each cell of a pile column as it is high there. The pile is flat in the middle and slopes
     * down to the ground at open edges (or to the height of a neighboring pile), so piles next to each other merge into
     * one carpet. Cells the pile block does not cover (leaf litter with fewer than four segments) stay empty. Leaves a
     * growing pile still lacks are dropped onto it from above ({@link #feedPiles}).
     */
    private void pinPile(int x, int y, int z, boolean burst, boolean instant) {
        int layers = pileHeight(x, y, z);
        int east = 0;
        int west = 0;
        int south = 0;
        int north = 0;
        int color = 0;
        int shape = 0;
        int cells = 0;
        if (layers > 0) {
            east = neighborPileHeight(x + 1, y, z);
            west = neighborPileHeight(x - 1, y, z);
            south = neighborPileHeight(x, y, z + 1);
            north = neighborPileHeight(x, y, z - 1);
            BlockState state = level.getBlockState(pileProbe.set(x, y, z));
            color = pileLook.color(state, level, pileProbe);
            shape = pileLook.kind(state);
            cells = terrain.piles.cells(state);
        }
        int missing = 0;
        for (int a = 0; a < 4; a++) {
            for (int b = 0; b < 4; b++) {
                int cx = x * 4 + a;
                int cz = z * 4 + b;
                LitterChunk chunk = field.chunkAtCell(cx, cz);
                if (chunk == null) {
                    continue;
                }
                int c = LitterField.index(cx, cz);
                int target = 0;
                double ground = Double.NaN;
                if (layers > 0 && (cells >> (a + 4 * b) & 1) != 0) {
                    float alongX = pileEdge(layers, a < 2 ? west : east, a == 0 || a == 3);
                    float alongZ = pileEdge(layers, b < 2 ? north : south, b == 0 || b == 3);
                    target = Math.min(LitterField.MAX_LAYERS, Math.max(1, Math.round((alongX + alongZ - layers) * LEAVES_PER_PILE_LAYER)));
                    ground = terrain.groundBelow((cx + 0.5) * CELL, y + 0.01, (cz + 0.5) * CELL, 1);
                    // No ground under the pile, or loose litter on another level in this cell: leave it alone.
                    if (Double.isNaN(ground) || chunk.loose(c) > 0 && Math.abs(chunk.base[c] - ground) > 0.3) {
                        target = 0;
                    }
                }
                if (target == chunk.pileTarget[c] && target == chunk.pinned[c]) {
                    continue;
                }
                int surplus = field.pin(cx, cz, target, ground, color, shape, instant);
                for (int k = 0; k < surplus; k++) {
                    if (burst && k < PILE_BURST && pool.free() > 0) {
                        int i = release(cx, cz, LeafPool.FALLING, (random.next() - 0.5F) * 0.12F, 0.06F + random.next() * 0.12F,
                                (random.next() - 0.5F) * 0.12F);
                        if (i >= 0) {
                            spinUp(i, 0.2F);
                            continue;
                        }
                    }
                    field.take(cx, cz, null);
                }
                missing += chunk.pileTarget[c] - chunk.pinned[c];
                field.queueRelax(cx, cz);
            }
        }
        if (missing > 0) {
            growPile(x, y, z, missing, color, shape);
        }
    }

    private void growPile(int x, int y, int z, int missing, int color, int shape) {
        for (GrowingPile pile : growingPiles) {
            if (pile.x == x && pile.z == z) {
                pile.y = y;
                pile.remaining = missing;
                pile.color = color;
                pile.shape = shape;
                pile.rounds = 0;
                return;
            }
        }
        if (growingPiles.size() < MAX_GROWING_PILES) {
            growingPiles.add(new GrowingPile(x, y, z, missing, color, shape));
        }
    }

    /**
     * Leaves fall onto growing piles, one per pile and tick: from the crown above (or from a little above the pile in the
     * open), so the pile is seen filling up the way leaves pile up anywhere else. Leaves the wind carries off land
     * elsewhere; after they had time to land, a pile still short of leaves gets a few more rounds.
     */
    private void feedPiles() {
        int budget = PILE_LEAVES_PER_TICK;
        for (Iterator<GrowingPile> it = growingPiles.iterator(); it.hasNext() && budget > 0; ) {
            GrowingPile pile = it.next();
            if (pile.wait > 0) {
                pile.wait--;
                continue;
            }
            if (pile.remaining <= 0) {
                int missing = pileMissing(pile.x, pile.z);
                if (missing <= 4 || ++pile.rounds > PILE_ROUNDS) {
                    it.remove();
                } else {
                    pile.remaining = missing;
                }
                continue;
            }
            if (pool.free() < 32) {
                return;
            }
            // Above a cell that still lacks leaves (piles are lower at their edges), a little off its middle.
            int cell = pileCellToFill(pile.x, pile.z);
            double x = (pile.x * 4 + (cell & 3) + 0.2 + random.next() * 0.6) * CELL;
            double z = (pile.z * 4 + (cell >> 2) + 0.2 + random.next() * 0.6) * CELL;
            double y = pile.y + 2.5 + random.next();
            for (int up = 1; up <= 16; up++) {
                if (level.getBlockState(pileProbe.set(pile.x, pile.y + up, pile.z)).is(BlockTags.LEAVES)) {
                    y = pile.y + up - 0.05;
                    break;
                }
            }
            TreeProfile profile = TreeKinds.profile(pile.shape);
            long hash = (long) (random.next() * Integer.MAX_VALUE) << 20 ^ (long) (random.next() * Integer.MAX_VALUE);
            int sprite = profile.sprite(random.next());
            float size = profile.leafSize(settings, random.next());
            spawn(x, y, z, 0.0F, 0.0F, 0.0F, profile.vary(pile.color, hash, profile.autumnShare(settings)), pile.color, pile.shape, sprite,
                    size, false);
            budget--;
            if (--pile.remaining == 0) {
                pile.wait = PILE_SETTLE_TICKS;
            }
        }
    }

    /** A random cell of a pile block (a + 4 b), chosen in proportion to how many leaves it still lacks. */
    private int pileCellToFill(int x, int z) {
        int missing = pileMissing(x, z);
        int pick = (int) (random.next() * missing);
        for (int cell = 0; cell < 16; cell++) {
            LitterChunk chunk = field.chunkAtCell(x * 4 + (cell & 3), z * 4 + (cell >> 2));
            if (chunk != null) {
                int c = LitterField.index(x * 4 + (cell & 3), z * 4 + (cell >> 2));
                pick -= Math.max(0, chunk.pileTarget[c] - chunk.pinned[c]);
                if (pick < 0) {
                    return cell;
                }
            }
        }
        return (int) (random.next() * 16);
    }

    /** Leaves a pile block's cells still lack. */
    private int pileMissing(int x, int z) {
        int missing = 0;
        for (int a = 0; a < 4; a++) {
            for (int b = 0; b < 4; b++) {
                LitterChunk chunk = field.chunkAtCell(x * 4 + a, z * 4 + b);
                if (chunk != null) {
                    int c = LitterField.index(x * 4 + a, z * 4 + b);
                    missing += Math.max(0, chunk.pileTarget[c] - chunk.pinned[c]);
                }
            }
        }
        return missing;
    }

    /**
     * Pile height (in eighths of a block) of the outer or inner cell row between the middle of a pile and one of its
     * edges: halfway to the neighbor's height at the edge, the full height in the middle.
     */
    private static float pileEdge(int layers, int neighbor, boolean outer) {
        float edge = (layers + neighbor) * 0.5F;
        return edge + (layers - edge) * (outer ? 0.25F : 0.75F);
    }

    /** Lowest pile block of the column through (x, y, z) or just under it; y if there is none. */
    private int pileBottom(int x, int y, int z) {
        int bottom = pileLayers(x, y, z) == 0 && pileLayers(x, y - 1, z) > 0 ? y - 1 : y;
        while (pileLayers(x, bottom, z) > 0 && pileLayers(x, bottom - 1, z) > 0) {
            bottom--;
        }
        return bottom;
    }

    /** Height in eighths of a block of the pile column standing on (x, y, z): full piles carry the next one. */
    private int pileHeight(int x, int y, int z) {
        int height = 0;
        for (int top = y; ; top++) {
            int layers = pileLayers(x, top, z);
            height += layers;
            if (layers < 8) {
                return height;
            }
        }
    }

    /** Height of a neighboring pile column above the level y, in eighths of a block. */
    private int neighborPileHeight(int x, int y, int z) {
        if (pileLayers(x, y, z) == 0) {
            return 0;
        }
        int bottom = pileBottom(x, y, z);
        return Math.max(0, pileHeight(x, bottom, z) - (y - bottom) * 8);
    }

    private int pileLayers(int x, int y, int z) {
        return terrain.piles.layers(level.getBlockState(pileProbe.set(x, y, z)));
    }

    private static final class GrowingPile {
        final int x;
        final int z;
        int y;
        int remaining;
        int color;
        int shape;
        int rounds;
        int wait;

        GrowingPile(int x, int y, int z, int remaining, int color, int shape) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.remaining = remaining;
            this.color = color;
            this.shape = shape;
        }
    }

    // ------------------------------------------------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------------------------------------------------

    private void clampSpeed(int i) {
        float speedSq = pool.vx[i] * pool.vx[i] + pool.vy[i] * pool.vy[i] + pool.vz[i] * pool.vz[i];
        if (speedSq > MAX_SPEED * MAX_SPEED) {
            float scale = MAX_SPEED / Mth.sqrt(speedSq);
            pool.vx[i] *= scale;
            pool.vy[i] *= scale;
            pool.vz[i] *= scale;
        }
    }

    /** Wraps an angle difference into [-pi/2, pi/2): a leaf flipped by half a turn looks the same. */
    private static float wrapHalfTurn(float angle) {
        return angle - Mth.PI * Math.round(angle / Mth.PI);
    }

    private static final class Shockwave {
        final double x;
        final double y;
        final double z;
        final float radius;
        final float strength;
        final float lift;
        final float speed;
        final float swirl;
        int budget;
        float front;

        Shockwave(double x, double y, double z, float radius, float strength, float lift, float speed, float swirl, int budget) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.radius = radius;
            this.strength = strength;
            this.lift = lift;
            this.speed = speed;
            this.swirl = swirl;
            this.budget = budget;
        }
    }
}
