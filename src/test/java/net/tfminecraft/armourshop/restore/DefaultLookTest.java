package net.tfminecraft.armourshop.restore;

import static net.tfminecraft.armourshop.restore.RestoreKit.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import dev.lone.itemsadder.api.CustomStack;
import java.util.*;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.tfminecraft.advancedcrafting.loaders.RecipeLoader;
import net.tfminecraft.advancedcrafting.objects.crafting.CraftingRecipe;
import net.tfminecraft.advancedcrafting.objects.data.CraftInput;
import net.tfminecraft.advancedcrafting.objects.data.CraftProvenance;
import net.tfminecraft.advancedcrafting.objects.schemes.ModelScheme;
import net.tfminecraft.advancedcrafting.utils.ModelApplier;
import net.tfminecraft.advancedcrafting.utils.ModelSchemeResolver;
import net.tfminecraft.armourshop.ArmourShop;
import net.tfminecraft.armourshop.Cache;
import net.tfminecraft.armourshop.enums.ArmorType;
import net.tfminecraft.armourshop.loaders.CategoryLoader;
import net.tfminecraft.armourshop.objects.*;
import net.tfminecraft.gunsandgadgets.GunsAndGadgets;
import net.tfminecraft.gunsandgadgets.guns.GunType;
import net.tfminecraft.gunsandgadgets.guns.data.GunCraftProvenance;
import net.tfminecraft.gunsandgadgets.guns.parts.GunPart;
import net.tfminecraft.gunsandgadgets.guns.skins.*;
import net.tfminecraft.gunsandgadgets.loader.SkinLoader;
import net.tfminecraft.gunsandgadgets.manager.GunManager;
import net.tfminecraft.gunsandgadgets.utils.GunStatRefresher;
import net.tfminecraft.magic.gear.*;
import net.tfminecraft.tlibs.TLibs;
import net.tfminecraft.tlibs.objects.api.ItemAPI;
import net.tfminecraft.tlibs.objects.api.subapi.ItemCreator;
import org.bukkit.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.*;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockito.MockedStatic;

@SuppressWarnings("deprecation")
class DefaultLookTest {
    private ArmourShop previous;
    private PluginManager plugins;
    private Logger logger;
    private ItemCreator creator;
    private RestoreKit kit;
    private MockedStatic<TLibs> tlibs;
    private MockedStatic<CategoryLoader> categories;
    private MockedStatic<CustomStack> custom;
    private final List<SkinCategory> loaded = new ArrayList<>();
    private String previousTable;

    @BeforeEach void setup() {
        MockBukkit.mock(); previous = ArmourShop.plugin; previousTable = Cache.defaultLookCategory;
        var plugin = mock(ArmourShop.class); when(plugin.getName()).thenReturn("ArmourShop"); when(plugin.namespace()).thenReturn("armourshop");
        var server = mock(Server.class); plugins = mock(PluginManager.class); logger = mock(Logger.class);
        when(plugin.getServer()).thenReturn(server); when(server.getPluginManager()).thenReturn(plugins); when(plugin.getLogger()).thenReturn(logger);
        ArmourShop.plugin = plugin;
        kit = new RestoreKit(); creator = mock(ItemCreator.class);
        var api = mock(ItemAPI.class); when(api.getArmorMerger()).thenReturn(kit.merger); when(api.getCreator()).thenReturn(creator);
        tlibs = mockStatic(TLibs.class); tlibs.when(TLibs::getItemAPI).thenReturn(api);
        categories = mockStatic(CategoryLoader.class); categories.when(CategoryLoader::get).thenReturn(loaded);
        custom = mockStatic(CustomStack.class);
    }
    @AfterEach void teardown() {
        custom.close(); categories.close(); tlibs.close(); kit.close();
        ArmourShop.plugin = previous; Cache.defaultLookCategory = previousTable; MockBukkit.unmock();
    }

    private void enable(String... names) { for (String name : names) when(plugins.isPluginEnabled(name)).thenReturn(true); }
    private ItemStack skinned() { return tag(mmo(modelled(Material.IRON_SWORD, 40, "Iron Longsword"), "LONGSWORDS", "IRON_LONGSWORD"), "ia", "tfmc.fancy"); }
    private void template(ItemStack template) { when(creator.getItemFromPath("m.LONGSWORDS.IRON_LONGSWORD")).thenReturn(template); }

    @Test void templateLookReplacesTheSkinAndItsTagsButKeepsOtherNames() {
        enable("MMOItems"); template(modelled(Material.IRON_SWORD, 8, "Iron Longsword"));
        var item = skinned(); var meta = item.getItemMeta(); meta.setDisplayName("My Blade"); item.setItemMeta(meta);
        var restored = DefaultLook.of(item);
        assertEquals(DefaultLook.Source.TEMPLATE, restored.source());
        assertEquals(8, restored.item().getItemMeta().getCustomModelData()); assertEquals("", read(restored.item(), "ia"));
        var reset = SkinReset.of(item);
        assertEquals("My Blade", reset.getItemMeta().getDisplayName());
        assertEquals("IRON_LONGSWORD", read(reset, "MMOITEMS_ITEM_ID"));
        assertNull(SkinReset.of(reset), "an item already in its own look offers no reset");
    }

    @Test void templatesWithoutModelsDyedLeatherAndItemsAdderLooks() {
        enable("MMOItems");
        var plain = modelled(Material.CHAINMAIL_HELMET, null, null);
        template(plain); var restored = DefaultLook.of(skinned()).item();
        assertEquals(Material.CHAINMAIL_HELMET, restored.getType()); assertFalse(restored.getItemMeta().hasCustomModelData());
        var leather = new ItemStack(Material.LEATHER_HELMET); var dye = (LeatherArmorMeta) leather.getItemMeta(); dye.setColor(Color.RED); leather.setItemMeta(dye);
        template(leather); assertEquals(Color.RED, ((LeatherArmorMeta) DefaultLook.of(skinned()).item().getItemMeta()).getColor());
        var dyedSkin = new ItemStack(Material.LEATHER_HELMET); var own = (LeatherArmorMeta) dyedSkin.getItemMeta(); own.setColor(Color.BLUE); dyedSkin.setItemMeta(own);
        assertNotEquals(Color.BLUE, ((LeatherArmorMeta) LookPaths.bare(dyedSkin).getItemMeta()).getColor());
        var iaTemplate = new ItemStack(Material.PAPER); template(iaTemplate);
        var stack = mock(CustomStack.class); when(stack.getNamespacedID()).thenReturn("tfmc:base");
        custom.when(() -> CustomStack.byItemStack(iaTemplate)).thenReturn(stack);
        var ia = DefaultLook.of(skinned()).item(); assertEquals("tfmc.base", read(ia, "ia")); assertEquals(Material.DIAMOND_HELMET, ia.getType());
    }

    @Test void noTemplateMeansNoKnownLook() {
        assertNull(DefaultLook.of(null)); assertNull(DefaultLook.of(new ItemStack(Material.AIR))); assertNull(DefaultLook.of(new ItemStack(Material.STONE)));
        assertNull(DefaultLook.of(skinned()), "MMOItems disabled");
        enable("MMOItems");
        assertNull(DefaultLook.of(modelled(Material.STICK, 1, "x")), "not an MMOItem");
        assertNull(DefaultLook.of(mmo(modelled(Material.STICK, 1, "x"), "LONGSWORDS", " ")), "blank id");
        assertNull(DefaultLook.of(skinned()), "template missing");
        template(new ItemStack(Material.AIR)); assertNull(DefaultLook.of(skinned()));
        assertNull(SkinReset.of(null)); assertNull(SkinReset.of(new ItemStack(Material.AIR)));
        assertNull(SkinReset.of(new ItemStack(Material.WRITABLE_BOOK)), "books are never reset");
        assertNull(SkinReset.of(skinned()));
    }

    @Test void defaultLookTableCoversPiecesWithoutACraftRecord() {
        enable("MMOItems"); template(modelled(Material.CHAINMAIL_HELMET, null, null)); Cache.defaultLookCategory = "a_default";
        var helmet = skinned();
        var table = mock(SkinCategory.class); categories.when(() -> CategoryLoader.getByString("a_default")).thenReturn(table);
        var unresolved = mock(SkinSet.class); var other = mock(SkinSet.class); var match = mock(SkinSet.class);
        var otherBase = mock(BaseSet.class); var base = mock(BaseSet.class);
        when(other.getSet()).thenReturn(otherBase); when(other.getPiece(ArmorType.HELMET)).thenReturn("v.iron_helmet");
        when(match.getSet()).thenReturn(base); when(match.getPiece(ArmorType.HELMET)).thenReturn("ia.tfmc:iron_light_helmet");
        when(base.contains(helmet, ArmorType.HELMET)).thenReturn(true);
        when(table.getSets()).thenReturn(Arrays.asList(null, unresolved, other, match));
        var restored = DefaultLook.of(helmet);
        assertEquals(DefaultLook.Source.TABLE, restored.source()); assertEquals("tfmc.iron_light_helmet", read(restored.item(), "ia"));
        when(table.getSets()).thenReturn(List.of(other));
        assertEquals(DefaultLook.Source.TEMPLATE, DefaultLook.of(helmet).source(), "no set holds the piece: template");
    }

    @Test void craftedPiecesWearTheirRecipeModel() {
        enable("AdvancedCrafting"); var item = skinned();
        try (var provenance = mockStatic(CraftProvenance.class); var recipes = mockStatic(RecipeLoader.class);
             var resolver = mockStatic(ModelSchemeResolver.class); var applier = mockStatic(ModelApplier.class)) {
            assertNull(DefaultLook.of(item), "no craft record and no template");
            var record = mock(CraftProvenance.class); var recipe = mock(CraftingRecipe.class); var scheme = mock(ModelScheme.class);
            List<CraftInput> inputs = List.of(); when(record.getRecipeId()).thenReturn("longsword"); when(record.getInputs()).thenReturn(inputs);
            provenance.when(() -> CraftProvenance.readFrom(item)).thenReturn(record);
            recipes.when(() -> RecipeLoader.getByString("longsword")).thenReturn(recipe);
            assertNull(DefaultLook.of(item), "no scheme");
            resolver.when(() -> ModelSchemeResolver.resolve(recipe, inputs)).thenReturn(scheme);
            assertNull(DefaultLook.of(item), "scheme without a model");
            applier.when(() -> ModelApplier.modelFor(scheme, recipe)).thenReturn("v.iron_sword.12");
            var restored = DefaultLook.of(item);
            assertEquals(DefaultLook.Source.CRAFTED, restored.source()); assertEquals(12, restored.item().getItemMeta().getCustomModelData());
        }
    }

    @Test void magicWeaponsWearTheirPartsModel() {
        enable("Magic", "MMOItems"); template(modelled(Material.IRON_SWORD, 8, null)); var item = skinned();
        try (var gear = mockStatic(GearProvenance.class); var models = mockStatic(GearModelResolver.class)) {
            assertEquals(DefaultLook.Source.TEMPLATE, DefaultLook.of(item).source(), "not a Magic weapon");
            List<PartDef> parts = List.of();
            gear.when(() -> GearProvenance.isGear(item)).thenReturn(true);
            gear.when(() -> GearProvenance.archetypeOf(item)).thenReturn(GearType.STAFF);
            gear.when(() -> GearProvenance.resolveParts(item)).thenReturn(parts);
            var fallback = DefaultLook.of(item);
            assertEquals(DefaultLook.Source.GEAR, fallback.source(), "parts without a model: the template's look");
            assertEquals(8, fallback.item().getItemMeta().getCustomModelData());
            models.when(() -> GearModelResolver.path(GearType.STAFF, parts)).thenReturn("vanilla.blaze_rod.5");
            var restored = DefaultLook.of(item);
            assertEquals(DefaultLook.Source.GEAR, restored.source()); assertEquals(Material.BLAZE_ROD, restored.item().getType());
        }
    }

    @Test void gunsGetTheDesignTheirPartsPick() {
        enable("GunsAndGadgets"); var item = skinned();
        var gg = mock(GunsAndGadgets.class); when(gg.getName()).thenReturn("GunsAndGadgets"); when(gg.namespace()).thenReturn("gunsandgadgets"); var guns = mock(GunManager.class); when(gg.getGunManager()).thenReturn(guns);
        var skin = mock(SkinData.class); when(skin.getId()).thenReturn("matchlock_rifle");
        List<GunPart> live = List.of();
        try (var refresher = mockStatic(GunStatRefresher.class); var provenance = mockStatic(GunCraftProvenance.class);
             var plugin = mockStatic(GunsAndGadgets.class); var skins = mockStatic(SkinLoader.class);
             var resolvers = mockConstruction(SkinResolver.class, (resolver, context) -> when(resolver.resolve(GunType.RIFLE, live)).thenReturn(skin))) {
            plugin.when(GunsAndGadgets::getInstance).thenReturn(gg); skins.when(SkinLoader::get).thenReturn(new HashMap<>());
            when(guns.applyModel(any(), eq(skin), any())).thenAnswer(call -> call.getArgument(0));
            assertNull(DefaultLook.of(item), "not a gun and no template");
            refresher.when(() -> GunStatRefresher.isGun(item)).thenReturn(true);
            assertNull(DefaultLook.of(item), "no craft record");
            var record = mock(GunCraftProvenance.class); provenance.when(() -> GunCraftProvenance.readFrom(item)).thenReturn(record);
            when(record.resolveStampedParts()).thenReturn(new GunCraftProvenance.ResolvedParts(live, List.of("gone")));
            assertNull(DefaultLook.of(item), "missing parts");
            when(record.resolveStampedParts()).thenReturn(new GunCraftProvenance.ResolvedParts(live, List.of()));
            assertNull(DefaultLook.of(item), "no gun type");
            var typeKey = new NamespacedKey("gunsandgadgets", "gun_type");
            var meta = item.getItemMeta(); meta.getPersistentDataContainer().set(typeKey, PersistentDataType.STRING, "CANNON"); item.setItemMeta(meta);
            assertNull(DefaultLook.of(item), "unknown gun type");
            meta.getPersistentDataContainer().set(typeKey, PersistentDataType.STRING, "PISTOL"); item.setItemMeta(meta);
            assertNull(DefaultLook.of(item), "no design for these parts");
            meta.getPersistentDataContainer().set(typeKey, PersistentDataType.STRING, "RIFLE"); item.setItemMeta(meta);
            var restored = DefaultLook.of(item);
            assertEquals(DefaultLook.Source.GUN, restored.source());
            assertEquals("matchlock_rifle", restored.item().getItemMeta().getPersistentDataContainer().get(new NamespacedKey("gunsandgadgets", "skin_id"), PersistentDataType.STRING));
            verify(guns).applyModel(any(), eq(skin), eq(SkinState.CARRY));
            when(guns.showLoaded(any(), eq(skin))).thenAnswer(call -> call.getArgument(0));
            when(guns.loadedBullets(any())).thenReturn(2); assertNotNull(DefaultLook.of(item));
            verify(guns).showLoaded(any(), eq(skin)); verify(guns, never()).applyModel(any(), any(), eq(SkinState.AIM));
        }
    }

    @Test void aBrokenIntegrationOnlyHidesTheItem() {
        enable("Magic"); var item = skinned();
        try (var gear = mockStatic(GearProvenance.class)) {
            gear.when(() -> GearProvenance.isGear(item)).thenThrow(new NoSuchMethodError("isGear"), new IllegalStateException("broken"));
            assertNull(DefaultLook.of(item));
            assertNull(DefaultLook.of(item));
            verify(logger, times(2)).warning(contains("no default look"));
        }
    }

    @Test void bareKeepsTheItemsAdderAutoUpdateFlag() {
        var crafted = tag(tag(tag(new ItemStack(Material.IRON_HELMET), "itemsadder/namespace", "tfmc"), "itemsadder/id", "fancy"), "itemsadder/override_auto_update", "1");
        var bare = LookPaths.bare(crafted);
        assertEquals("", read(bare, "itemsadder/namespace")); assertEquals("", read(bare, "itemsadder/id"));
        assertEquals("1", read(bare, "itemsadder/override_auto_update"), "AdvancedCrafting's flag stays");
        var skinOnly = tag(tag(new ItemStack(Material.IRON_HELMET), "itemsadder/namespace", "tfmc"), "itemsadder/id", "fancy");
        assertTrue(LookPaths.bare(skinOnly).getItemMeta().getPersistentDataContainer().getKeys().isEmpty(), "an emptied compound goes");
        assertDoesNotThrow(() -> LookPaths.bare(new ItemStack(Material.IRON_HELMET)));
    }

    @Test void lookPathsOnlyAcceptResolvableVanillaAndItemsAdderLooks() {
        var bare = new ItemStack(Material.IRON_SWORD);
        for (String bad : new String[] { null, " ", "m.sword.iron", "v", "v.not_a_material", "v.air", "v.stick.x", "ia.missing:look" })
            assertNull(LookPaths.apply(bare.clone(), bad), String.valueOf(bad));
        assertEquals(Material.STICK, LookPaths.apply(bare.clone(), "v.stick").getType());
        doReturn(null).when(kit.merger).merge(any(), any(), eq("ia.tfmc:null"));
        assertNull(LookPaths.apply(bare.clone(), "ia.tfmc:null"));
    }

    @Test void renamingSkinsKeepTheOwnNameForTheReset() {
        var unnamed = new ItemStack(Material.IRON_SWORD); var first = new ItemStack(Material.IRON_SWORD);
        SkinNames.remember(unnamed, first); assertEquals("", saved(first));
        var named = modelled(Material.IRON_SWORD, null, null); var meta = named.getItemMeta(); meta.displayName(Component.text("Iron Longsword")); named.setItemMeta(meta);
        var second = new ItemStack(Material.IRON_SWORD); SkinNames.remember(named, second);
        assertEquals(Component.text("Iron Longsword"), GsonComponentSerializer.gson().deserialize(saved(second)));
        var third = modelled(Material.IRON_SWORD, null, "Royal Longsword"); SkinNames.remember(second, third); assertEquals(saved(second), saved(third), "a second skin keeps the first name");
        assertDoesNotThrow(() -> SkinNames.remember(new ItemStack(Material.AIR), third));

        var restored = third.clone(); var renamed = restored.getItemMeta(); renamed.setDisplayName("Royal Longsword"); restored.setItemMeta(renamed);
        SkinNames.restore(third, restored, DefaultLook.Source.TEMPLATE);
        assertEquals(Component.text("Iron Longsword"), restored.getItemMeta().displayName()); assertNull(saved(restored));
        var cleared = first.clone();
        SkinNames.restore(first, cleared, DefaultLook.Source.GUN); assertFalse(cleared.getItemMeta().hasDisplayName());

        var skinnedName = modelled(Material.IRON_SWORD, null, "Royal Longsword"); SkinNames.remember(named, skinnedName);
        assertEquals("Royal Longsword", skinnedName.getItemMeta().getPersistentDataContainer().get(SkinNames.skinKey(), PersistentDataType.STRING));
        var anvil = skinnedName.clone(); var anvilMeta = anvil.getItemMeta(); anvilMeta.setDisplayName("Grandpa's Blade"); anvil.setItemMeta(anvilMeta);
        SkinNames.restore(anvil, anvil, DefaultLook.Source.TEMPLATE);
        assertEquals("Grandpa's Blade", anvil.getItemMeta().getDisplayName(), "renamed after the skin: the player's name stays");
        assertNull(saved(anvil)); assertFalse(anvil.getItemMeta().getPersistentDataContainer().has(SkinNames.skinKey()));
        var older = skinnedName.clone(); var olderMeta = older.getItemMeta(); olderMeta.getPersistentDataContainer().remove(SkinNames.skinKey()); olderMeta.setDisplayName("Other"); older.setItemMeta(olderMeta);
        SkinNames.restore(older, older, DefaultLook.Source.TEMPLATE);
        assertEquals(Component.text("Iron Longsword"), older.getItemMeta().displayName(), "saved before skin names were kept");
        var renamedThenSkinned = skinnedName.clone(); var bob = renamedThenSkinned.getItemMeta(); bob.setDisplayName("Bob"); renamedThenSkinned.setItemMeta(bob);
        var second2 = modelled(Material.IRON_SWORD, null, "Gilded Longsword"); SkinNames.remember(renamedThenSkinned, second2);
        SkinNames.restore(second2, second2, DefaultLook.Source.TEMPLATE);
        assertEquals("Bob", second2.getItemMeta().getDisplayName(), "an anvil name between two renaming skins comes back");
        var unnamedSince = skinnedName.clone(); var blank = unnamedSince.getItemMeta(); blank.displayName(null); unnamedSince.setItemMeta(blank);
        var third2 = modelled(Material.IRON_SWORD, null, "Gilded Longsword"); SkinNames.remember(unnamedSince, third2);
        assertEquals("", saved(third2), "name cleared since the skin: no name to give back");
    }

    @Test void itemsRenamedBeforeNamesWereKeptGetTheirOwnName() {
        var set = mock(SkinSet.class); var quiet = mock(SkinSet.class); var category = mock(SkinCategory.class);
        when(set.addName()).thenReturn(true); when(set.getPiece(ArmorType.ITEM)).thenReturn("localmodel(iron_sword.41)");
        when(set.getName()).thenReturn("Royal"); when(set.getFormattedPieceName(ArmorType.ITEM)).thenReturn("Royal Longsword");
        when(category.getSets()).thenReturn(Arrays.asList(null, quiet, set)); loaded.add(category);
        var item = modelled(Material.IRON_SWORD, 41, "Royal Longsword"); mmo(item, "LONGSWORDS", "IRON_LONGSWORD");
        var copy = item.clone(); SkinNames.restore(item, copy, DefaultLook.Source.TEMPLATE);
        assertEquals("Royal Longsword", copy.getItemMeta().getDisplayName(), "MMOItems off: keep");
        enable("MMOItems");
        ItemStack[] own = { modelled(Material.IRON_SWORD, 8, "Steel Longsword") };
        var builder = DefaultLook.builder;
        try {
            DefaultLook.builder = data -> own[0];
            var reskinned = item.clone(); SkinNames.remember(item, reskinned);
            assertTrue(saved(reskinned).contains("Steel Longsword"), "re-skinning a legacy name saves the own name");
            try (var refresher = mockStatic(GunStatRefresher.class)) {
                enable("GunsAndGadgets"); refresher.when(() -> GunStatRefresher.isGun(any())).thenReturn(true);
                var gun = item.clone(); SkinNames.remember(item, gun);
                assertTrue(saved(gun).contains("Royal Longsword"), "gun names are G&G's: kept as they were");
            }
            SkinNames.restore(item, copy, DefaultLook.Source.CRAFTED); assertEquals("Steel Longsword", copy.getItemMeta().getDisplayName(), "the material name AC wrote");
            own[0] = modelled(Material.IRON_SWORD, 8, null); copy = item.clone();
            SkinNames.restore(item, copy, DefaultLook.Source.GEAR); assertFalse(copy.getItemMeta().hasDisplayName());
            copy = item.clone(); SkinNames.restore(item, copy, DefaultLook.Source.GUN); assertEquals("Royal Longsword", copy.getItemMeta().getDisplayName(), "gun names stay");
            var command = modelled(Material.IRON_SWORD, 41, "Royal"); mmo(command, "LONGSWORDS", "IRON_LONGSWORD"); copy = command.clone();
            SkinNames.restore(command, copy, DefaultLook.Source.TEMPLATE); assertFalse(copy.getItemMeta().hasDisplayName(), "/armourshop model apply names by the set");
            var plain = modelled(Material.IRON_SWORD, 41, "Royal"); copy = plain.clone();
            SkinNames.restore(plain, copy, DefaultLook.Source.TEMPLATE); assertEquals("Royal", copy.getItemMeta().getDisplayName(), "not an MMOItem: keep");
            DefaultLook.builder = data -> { throw new IllegalStateException("broken"); };
            copy = item.clone(); SkinNames.restore(item, copy, DefaultLook.Source.TEMPLATE);
            assertEquals("Royal Longsword", copy.getItemMeta().getDisplayName()); verify(logger).warning(contains("could not rebuild"));
        } finally {
            DefaultLook.builder = builder;
        }
        var other = modelled(Material.IRON_SWORD, 41, "Royal Helmet"); copy = other.clone();
        SkinNames.restore(other, copy, DefaultLook.Source.TEMPLATE); assertEquals("Royal Helmet", copy.getItemMeta().getDisplayName());
        assertFalse(SkinNames.wearsSkinName(new ItemStack(Material.IRON_SWORD)));
    }

    @Test void differencesCoverTypeModelNameGunSkinAndTagsButNotDye() {
        var base = modelled(Material.IRON_SWORD, 8, "Sword");
        assertFalse(SkinReset.differs(base, base.clone()));
        assertTrue(SkinReset.differs(base, modelled(Material.GOLDEN_SWORD, 8, "Sword")));
        assertTrue(SkinReset.differs(base, modelled(Material.IRON_SWORD, 9, "Sword")));
        assertTrue(SkinReset.differs(base, modelled(Material.IRON_SWORD, 8, "Other")));
        var gun = base.clone(); var gunMeta = gun.getItemMeta(); gunMeta.getPersistentDataContainer().set(new NamespacedKey("gunsandgadgets", "skin_id"), PersistentDataType.STRING, "x"); gun.setItemMeta(gunMeta);
        assertTrue(SkinReset.differs(base, gun));
        assertTrue(SkinReset.differs(base, tag(base.clone(), "ia", "tfmc.x")));
        assertTrue(SkinReset.differs(base, tag(base.clone(), "amodel", "tfmc:x")));
        var red = new ItemStack(Material.LEATHER_HELMET); var dye = (LeatherArmorMeta) red.getItemMeta(); dye.setColor(Color.RED); red.setItemMeta(dye);
        assertFalse(SkinReset.differs(red, new ItemStack(Material.LEATHER_HELMET)), "dye alone is no skin");
    }

    @Test void setsGiveEachPiecesPath() {
        var yaml = new org.bukkit.configuration.file.YamlConfiguration(); yaml.set("name", "Knight");
        for (ArmorType type : ArmorType.values()) yaml.set(type.name().toLowerCase(Locale.ROOT), "path_" + type);
        var set = new SkinSet("knight", yaml);
        for (ArmorType type : ArmorType.values()) assertEquals("path_" + type, set.getPiece(type));
        assertNull(new SkinSet("empty", new org.bukkit.configuration.file.YamlConfiguration()).getPiece(ArmorType.BOOTS));
    }

    @Test void baseSetsListEveryPiece() {
        var yaml = new org.bukkit.configuration.file.YamlConfiguration();
        for (String piece : List.of("helmet", "chestplate", "leggings", "boots", "item")) yaml.set(piece, List.of("armors." + piece));
        assertEquals(List.of("m.armors.helmet", "m.armors.chestplate", "m.armors.leggings", "m.armors.boots", "m.armors.item"),
                new BaseSet("all", yaml).getPieces().stream().map(ArmorPiece::getPath).toList());
    }

    private static String saved(ItemStack item) {
        return item.getItemMeta().getPersistentDataContainer().get(new NamespacedKey("armourshop", "original_name"), PersistentDataType.STRING);
    }
}
