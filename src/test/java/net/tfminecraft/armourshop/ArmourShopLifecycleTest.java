package net.tfminecraft.armourshop;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import java.nio.file.*;
import java.util.*;
import net.tfminecraft.armourshop.holder.ASInventoryHolder;
import net.tfminecraft.armourshop.loaders.*;
import net.tfminecraft.armourshop.pack.apply.PackPullScheduler;
import net.tfminecraft.armourshop.pack.catalog.CatalogSyncService;
import net.tfminecraft.armourshop.pack.delete.DeletableSubmissionCache;
import net.tfminecraft.armourshop.pack.reload.*;
import net.tfminecraft.tlibs.feedback.MessageType;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.*;
import org.mockbukkit.mockbukkit.MockBukkit;

@org.junit.jupiter.api.extension.ExtendWith(Said.class)
class ArmourShopLifecycleTest {
    ArmourShop previous;
    @BeforeEach void setup(){previous=ArmourShop.plugin;MockBukkit.mock();}
    @AfterEach void cleanup(){MockBukkit.unmock();ArmourShop.plugin=previous;}
    @Test void enableReloadAndDisableKeepPendingWorkAndConfigureCommands()throws Exception{
        try(var config=mockConstruction(ConfigLoader.class);var categories=mockConstruction(CategoryLoader.class);var bases=mockConstruction(BaseSetLoader.class);var permissions=mockConstruction(PermissionGroupsLoader.class);var skins=mockConstruction(SkinSetLoader.class);
            var queues=mockConstruction(PendingReloadQueue.class,(q,c)->{when(q.isEmpty()).thenReturn(false);when(q.size()).thenReturn(2);});var reloads=mockConstruction(DeferredIaReloadService.class);var schedulers=mockConstruction(PackPullScheduler.class);var deletable=mockStatic(DeletableSubmissionCache.class);var catalog=mockStatic(CatalogSyncService.class)){
            ArmourShop plugin=MockBukkit.load(ArmourShop.class);assertSame(plugin,ArmourShop.plugin);
            assertSame(queues.constructed().getFirst(),plugin.getPendingReloadQueue());assertSame(reloads.constructed().getFirst(),plugin.getDeferredIaReloadService());
            verify(plugin.getPendingReloadQueue()).load();verify(plugin.getDeferredIaReloadService()).requestFlush(true);verify(schedulers.constructed().getFirst()).start();
            assertNotNull(plugin.getCommand("armourshop").getExecutor());assertNotNull(plugin.getCommand("armourshop").getTabCompleter());
            for(String file:List.of("config.yml","categories.yml","base-sets.yml","permission-groups.yml"))assertTrue(Files.exists(plugin.getDataFolder().toPath().resolve(file)));
            Path categoryDir=plugin.getDataFolder().toPath().resolve("Categories");Files.createDirectory(categoryDir.resolve("nested"));Path skin=Files.writeString(categoryDir.resolve("staff.yml"),"test: true\n");
            plugin.createFolders();plugin.createConfigs();plugin.reload();verify(skins.constructed().getFirst()).load(skin.toFile());
            Path texts=plugin.getDataFolder().toPath().resolve("messages.yml");assertTrue(Files.exists(texts.resolveSibling("messages-default.yml")));
            Player player=mock(Player.class);plugin.reloadMessage(player);assertEquals(List.of("Reloading...","Settings reloaded."),Said.to(player));
            Files.writeString(texts,"skin: {gone: 'x'}\n");plugin.reloadMessage(player);assertEquals("messages.yml has mistakes: 1. See /tlibs messages check.",Said.to(player).getLast());assertEquals(5,Said.to(player).size());
            for(var one:Said.sent().all())assertEquals(MessageType.STAFF,one.message().type());
            verify(plugin.getPendingReloadQueue(),times(1)).load();
            var shopper=MockBukkit.getMock().addPlayer();var other=MockBukkit.getMock().addPlayer();
            var chest=MockBukkit.getMock().createInventory(null,9);var menu=MockBukkit.getMock().createInventory(new ASInventoryHolder(ASInventoryHolder.Menu.TYPE,false),9);
            shopper.openInventory(menu);other.openInventory(chest);plugin.reload();// only the shop's own menus close
            assertNotSame(menu,shopper.getOpenInventory().getTopInventory());assertSame(chest,other.getOpenInventory().getTopInventory());
            plugin.onDisable();verify(schedulers.constructed().getFirst()).stop();
            try(var paths=Files.walk(plugin.getDataFolder().toPath())){for(Path path:paths.sorted(Comparator.reverseOrder()).toList())Files.delete(path);}
            Files.createDirectories(texts);// messages.yml cannot be read or written: the rest still starts
            plugin.onEnable();assertTrue(Files.isDirectory(categoryDir));assertTrue(Files.exists(plugin.getDataFolder().toPath().resolve("config.yml")));assertFalse(Texts.problems().isEmpty());
            verify(schedulers.constructed().getLast()).start();
            MockBukkit.getMock().getPluginManager().disablePlugin(plugin);
        }
    }
    @Test void aStartThatFailsWritesNothingAndReportsNothingToTheWebsite()throws Exception{
        try(var config=mockConstruction(ConfigLoader.class,(loader,c)->doThrow(new IllegalStateException("bad config")).when(loader).load(any()));var schedulers=mockConstruction(PackPullScheduler.class);
            var queues=mockConstruction(PendingReloadQueue.class);var reloads=mockConstruction(DeferredIaReloadService.class);var catalog=mockStatic(CatalogSyncService.class)){
            assertThrows(RuntimeException.class,()->MockBukkit.load(ArmourShop.class));ArmourShop plugin=ArmourShop.plugin;
            // Again with files of its own: all of them stay as they are.
            Path folder=plugin.getDataFolder().toPath();List<String> files=List.of("pending-reload.yml","categories.yml","config.yml","base-sets.yml","permission-groups.yml","messages.yml","Categories/own.yml");
            for(String file:files)Files.writeString(folder.resolve(file),"own: "+file+"\n");
            assertThrows(IllegalStateException.class,plugin::onEnable);plugin.onDisable();
            for(String file:files)assertEquals("own: "+file+"\n",Files.readString(folder.resolve(file)));
            assertTrue(schedulers.constructed().isEmpty());assertTrue(queues.constructed().isEmpty());assertTrue(reloads.constructed().isEmpty());catalog.verifyNoInteractions();
        }
    }
    @Test void disableBeforeEnableIsSafe(){ArmourShop uninitialized=mock(ArmourShop.class);doCallRealMethod().when(uninitialized).onDisable();uninitialized.onDisable();}
}
