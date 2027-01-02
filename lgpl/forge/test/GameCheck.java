import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;

import com.google.common.base.Function;
import com.google.common.base.Optional;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSetMultimap;
import com.google.common.collect.Multimaps;
import com.google.common.collect.SetMultimap;
import modern189.ports.Headless;
import net.minecraft.block.Block;
import net.minecraft.block.BlockFalling;
import net.minecraft.block.BlockRedstoneTorch;
import net.minecraft.block.BlockSand;
import net.minecraft.block.BlockStoneSlab;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockState;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.ContainerEnchantment;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockPos;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.client.model.IFlexibleBakedModel;
import net.minecraftforge.client.model.IPerspectiveAwareModel;
import net.minecraftforge.client.model.ItemLayerModel;
import net.minecraftforge.client.model.TRSRTransformation;
import net.minecraftforge.common.property.ExtendedBlockState;
import net.minecraftforge.common.property.IExtendedBlockState;
import net.minecraftforge.common.property.IUnlistedProperty;
import net.minecraftforge.common.property.Properties;
import net.minecraftforge.fml.common.DummyModContainer;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.ModMetadata;
import net.minecraftforge.fml.common.discovery.ASMDataTable;
import net.minecraftforge.fml.common.discovery.ContainerType;
import net.minecraftforge.fml.common.discovery.ModCandidate;

/** Run by build-forge.ps1 in the game's own classes, without a window: what 0035, 0036 and 0037 change. */
public class GameCheck {
    private static int failed;

    public static void main(String[] args) throws Exception {
        Headless.start();
        World world = Headless.world();
        EntityPlayer player = Headless.player(world);

        ContainerEnchantment table = new ContainerEnchantment(player.inventory, world, new BlockPos(0, 64, 0));
        ItemStack books = new ItemStack(Items.book, 3);
        books.setStackDisplayName("Mine");
        player.inventory.mainInventory[9] = books;
        int from = 0;
        while (table.getSlot(from).getStack() != books) {
            from++;
        }
        table.transferStackInSlot(player, from);
        ItemStack moved = table.getSlot(0).getStack();
        check("one of a stack of named books", "1 Mine, 2 Mine", moved.stackSize + " " + moved.getDisplayName() + ", " + books.stackSize + " " + books.getDisplayName());

        world.setBlockState(new BlockPos(5, 60, 5), Blocks.stone.getDefaultState());
        IBlockState red = Blocks.sand.getDefaultState().withProperty(BlockSand.VARIANT, BlockSand.EnumType.RED_SAND);
        BlockFalling.fallInstantly = true;
        try {
            world.setBlockState(new BlockPos(5, 70, 5), red, 2);
            Blocks.sand.updateTick(world, new BlockPos(5, 70, 5), red, new Random(1));
        } finally {
            BlockFalling.fallInstantly = false;
        }
        check("red sand fallen at once", red, world.getBlockState(new BlockPos(5, 61, 5)));

        Chunk chunk = new Chunk(world, 9, 9);
        int[] heights = new int[256];
        Arrays.fill(heights, 70);
        heights[17] = 64;
        chunk.setHeightMap(heights);
        check("lowest height of a loaded chunk", 64, chunk.getLowestHeight());

        EnchantmentHelper.applyThornEnchantments(player, player);
        EnchantmentHelper.applyArthropodEnchantments(player, player);
        EnchantmentHelper.getEnchantmentModifierDamage(player.getInventory(), DamageSource.causePlayerDamage(player));
        List<String> kept = new ArrayList<String>();
        for (Field field : EnchantmentHelper.class.getDeclaredFields()) {
            field.setAccessible(true);
            Object iterator = field.get(null);
            for (Field inside : iterator.getClass().getDeclaredFields()) {
                inside.setAccessible(true);
                Object value = iterator.getClass().getName().contains("EnchantmentHelper") ? inside.get(iterator) : null;
                if (value == player || value instanceof DamageSource) {
                    kept.add(inside.getName());
                }
            }
        }
        check("entities kept after a hit", Collections.emptyList(), kept);

        Field toggles = BlockRedstoneTorch.class.getDeclaredField("toggles");
        toggles.setAccessible(true);
        check("torches hold no world", true, toggles.get(null) instanceof WeakHashMap);

        annotations();
        blockStates();
        flatItems();
        closing();
        System.out.println("RESULT game " + (failed == 0 ? "PASS" : "FAIL"));
        System.exit(failed);
    }

    private static void annotations() throws Exception {
        final ASMDataTable table = new ASMDataTable();
        List<ModContainer> mods = new ArrayList<ModContainer>();
        for (int i = 0; i < 100; i++) {
            final File jar = new File("mods/mod" + i / 2 + ".jar"); // two mods in each
            ModCandidate candidate = new ModCandidate(jar, jar, ContainerType.JAR);
            for (int a = 0; a < (i % 7 == 0 ? 0 : 200); a++) {
                table.addASMData(candidate, "Annotation" + a % 9, "a/Class" + i + "_" + a, "x", null);
            }
            ModMetadata data = new ModMetadata();
            data.modId = "mod" + i;
            mods.add(new DummyModContainer(data) {
                @Override
                public File getSource() {
                    return jar;
                }
            });
            table.addContainer(mods.get(i));
        }
        final ModContainer none = new DummyModContainer(new ModMetadata());
        table.addContainer(none);
        Field all = ASMDataTable.class.getDeclaredField("globalAnnotationData");
        all.setAccessible(true);
        @SuppressWarnings("unchecked")
        SetMultimap<String, ASMDataTable.ASMData> global = (SetMultimap<String, ASMDataTable.ASMData>) all.get(table);
        long start = System.nanoTime();
        table.getAnnotationsFor(mods.get(0));
        long now = System.nanoTime() - start, before = 0;
        boolean same = table.getAnnotationsFor(none).isEmpty();
        for (final ModContainer mod : mods) {
            start = System.nanoTime();
            Map<String, ?> old = ImmutableSetMultimap.copyOf(Multimaps.filterValues(global, data -> mod.getSource().equals(data.getCandidate().getModContainer()))).asMap();
            before += System.nanoTime() - start;
            same &= old.equals(table.getAnnotationsFor(mod).asMap()) && new ArrayList<Object>(old.keySet()).equals(new ArrayList<Object>(table.getAnnotationsFor(mod).keySet()));
        }
        check("annotations of each mod", true, same);
        System.out.println("annotations of 100 mods: " + now / 1000 + " us, one mod after the other " + before / 1000 + " us");
    }

    /** A closed game ends, also after a world that did not start: crashed(null), from IntegratedServer.finalTick. */
    /** Every state of every block finds its neighbours without a table, and gives mods the same one as before when they ask. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void blockStates() throws Exception {
        Field table = BlockState.StateImplementation.class.getDeclaredField("propertyValueTable");
        table.setAccessible(true);
        int tables = 0, wrong = 0;
        for (Block block : Block.blockRegistry) {
            Map<Map, IBlockState> all = new HashMap<Map, IBlockState>();
            for (IBlockState state : block.getBlockState().getValidStates()) {
                all.put(state.getProperties(), state);
                tables += table.get(state) == null ? 0 : 1;
            }
            for (IBlockState state : all.values()) {
                int others = 0;
                for (IProperty property : state.getPropertyNames()) {
                    wrong += state.getValue(property) == state.getProperties().get(property) ? 0 : 1;
                    for (Comparable value : (Iterable<Comparable>) property.getAllowedValues()) {
                        Map<IProperty, Comparable> changed = new HashMap<IProperty, Comparable>(state.getProperties());
                        changed.put(property, value);
                        IBlockState expected = all.get(changed);
                        wrong += state.withProperty(property, value) == expected ? 0 : 1;
                        if (expected != state) {
                            others++;
                            wrong += ((BlockState.StateImplementation) state).getPropertyValueTable().get(property, value) == expected ? 0 : 1;
                        }
                    }
                }
                wrong += ((BlockState.StateImplementation) state).getPropertyValueTable().size() == others ? 0 : 1;
            }
        }
        check("block states: tables made, wrong neighbours", "0, 0", tables + ", " + wrong);

        IBlockState stone = Blocks.stone.getDefaultState();
        String refused = "";
        try {
            stone.getValue(BlockSand.VARIANT);
        } catch (IllegalArgumentException e) {
            refused += "get ";
        }
        try {
            stone.withProperty(BlockSand.VARIANT, BlockSand.EnumType.SAND);
        } catch (IllegalArgumentException e) {
            refused += "set ";
        }
        try {
            Blocks.stone_slab.getDefaultState().withProperty(BlockStoneSlab.VARIANT, null);
        } catch (IllegalArgumentException e) {
            refused += "value";
        }
        check("block states refuse what they do not have", "get set value", refused);

        PropertyInteger level = PropertyInteger.create("level", 0, 3);
        Properties.PropertyAdapter<Integer> more = new Properties.PropertyAdapter<Integer>(PropertyInteger.create("more", 0, 9));
        IExtendedBlockState extended = (IExtendedBlockState) new ExtendedBlockState(Blocks.stone, new IProperty[] {level}, new IUnlistedProperty[] {more}).getBaseState();
        IExtendedBlockState changed = (IExtendedBlockState) extended.withProperty(more, 5).withProperty(level, 2);
        check("an extended state keeps both kinds of values", "2 5 3 5 2 true", changed.getValue(level) + " " + changed.getValue(more) + " " + changed.withProperty(level, 3).getValue(level) + " "
                + ((IExtendedBlockState) changed.withProperty(level, 3)).getValue(more) + " " + changed.getClean().getValue(level) + " " + (changed.getClean() == extended.withProperty(level, 2)));
    }

    /** A flat item makes its 3D quads only when asked, and they are those of getQuadsForSprite. */
    private static void flatItems() throws Exception {
        final TextureAtlasSprite[] sprites = {new Picture(1), new Picture(2)};
        Function<ResourceLocation, TextureAtlasSprite> textures = new Function<ResourceLocation, TextureAtlasSprite>() {
            @Override
            public TextureAtlasSprite apply(ResourceLocation name) {
                return sprites[name.getResourcePath().equals("b") ? 1 : 0];
            }
        };
        ItemLayerModel model = new ItemLayerModel(ImmutableList.of(new ResourceLocation("a"), new ResourceLocation("b")));
        List<BakedQuad> expected = new ArrayList<BakedQuad>();
        for (int i = 0; i < 2; i++) {
            expected.addAll(model.getQuadsForSprite(i, sprites[i], DefaultVertexFormats.ITEM, Optional.of(TRSRTransformation.identity())));
        }
        IFlexibleBakedModel baked = model.bake(model.getDefaultState(), DefaultVertexFormats.ITEM, textures);
        Field layers = baked.getClass().getDeclaredField("layers");
        layers.setAccessible(true);
        Field quads = layers.get(baked).getClass().getDeclaredField("quads");
        quads.setAccessible(true);
        IFlexibleBakedModel flat = (IFlexibleBakedModel) ((IPerspectiveAwareModel) baked).handlePerspective(TransformType.GUI).getLeft();
        List<BakedQuad> south = new ArrayList<BakedQuad>();
        for (BakedQuad quad : expected) {
            if (quad.getFace() == EnumFacing.SOUTH) {
                south.add(quad);
            }
        }
        check("a flat item in the inventory", describe(south), describe(flat.getGeneralQuads()));
        check("its 3D quads are not made yet", true, quads.get(layers.get(baked)) == null);
        for (TextureAtlasSprite sprite : sprites) {
            sprite.clearFramesTextureData();
        }
        check("its 3D quads", describe(expected), describe(baked.getGeneralQuads()));
        check("made once", true, baked.getGeneralQuads() == baked.getGeneralQuads() && ((IPerspectiveAwareModel) flat).handlePerspective(TransformType.GROUND).getLeft() == baked);
    }

    private static String describe(List<BakedQuad> quads) {
        StringBuilder text = new StringBuilder().append(quads.size());
        for (BakedQuad quad : quads) {
            text.append(' ').append(quad.getFace()).append(quad.getTintIndex()).append(Arrays.hashCode(quad.getVertexData()));
        }
        return text.toString();
    }

    /** 20 x 16 random pixels, some of them transparent. */
    private static final class Picture extends TextureAtlasSprite {
        Picture(int seed) {
            super("picture" + seed);
            Random random = new Random(seed);
            int[][] pixels = {new int[20 * 16]};
            for (int i = 0; i < pixels[0].length; i++) {
                pixels[0][i] = random.nextBoolean() ? -1 : 0;
            }
            setIconWidth(20);
            setIconHeight(16);
            setFramesTextureData(new ArrayList<int[][]>(Collections.singletonList(pixels)));
            initSprite(64, 64, 16 * seed, 0, false);
        }
    }

    private static void closing() throws Exception {
        Field unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        Minecraft game = (Minecraft) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(Minecraft.class);
        game.crashed(null);
        System.setSecurityManager(new SecurityManager() {
            @Override
            public void checkExit(int status) {
                throw new SecurityException("exit " + status);
            }

            @Override
            public void checkPermission(java.security.Permission permission) {
            }
        });
        try {
            game.shutdownMinecraftApplet();
            check("a closed game ends", "exit 0", "the method came back");
        } catch (RuntimeException e) {
            check("a closed game ends", "exit 0", e.getMessage());
        } finally {
            System.setSecurityManager(null);
        }
    }

    private static void check(String what, Object expected, Object got) {
        if (!expected.equals(got)) {
            failed++;
            System.out.println("FAIL " + what + ": " + got + ", not " + expected);
        }
    }
}
