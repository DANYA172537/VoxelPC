package ua.voxelpc;

import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.*;

@Mod(VoxelPC.ID)
public final class VoxelPC {
    public static final String ID = "voxelpc";
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, ID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, ID);
    public static final RegistryObject<Block> TOWER = part("tower", Tower::new);
    public static final RegistryObject<Block> MONITOR = part("monitor", Monitor::new);
    public static final RegistryObject<Block> KEYBOARD = part("keyboard", () -> new Part(Part.KEYS));
    public static final RegistryObject<Item> DISK = ITEMS.register("floppy_disk", BootDisk::new);
    public static final RegistryObject<Item> USB = ITEMS.register("usb", FlashDrive::new);
    public static final RegistryObject<Block> ROUTER=part("router",Router::new);
    public static final RegistryObject<Item> CABLE=ITEMS.register("cable",()->new Item(new Item.Properties()));
    public static final RegistryObject<BlockEntityType<Router.Device>> ROUTER_ENTITY=ENTITIES.register("router",
        ()->BlockEntityType.Builder.of(Router.Device::new,ROUTER.get()).build(null));
    public static final RegistryObject<BlockEntityType<Computer>> PC = ENTITIES.register("tower",
        () -> BlockEntityType.Builder.of(Computer::new, TOWER.get()).build(null));

    private static RegistryObject<Block> part(String name, java.util.function.Supplier<Block> factory) {
        RegistryObject<Block> block = BLOCKS.register(name, factory);
        ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties().stacksTo(name.equals("tower") ? 1 : 64)));
        return block;
    }

    public VoxelPC() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        bus.addListener(this::creative);
        FlashNetwork.register();
        Lan.register();
    }

    private void creative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(TOWER.get());
            event.accept(MONITOR.get());
            event.accept(KEYBOARD.get());
            event.accept(DISK.get());
            event.accept(USB.get());
            event.accept(ROUTER.get());
            event.accept(CABLE.get());
        }
    }
}
