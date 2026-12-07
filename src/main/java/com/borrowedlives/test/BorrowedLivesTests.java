package com.borrowedlives.test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.borrowedlives.Config;
import com.borrowedlives.BorrowedLives;
import com.borrowedlives.altar.AltarBlockEntity;
import com.borrowedlives.item.AltarCompassItem;
import com.borrowedlives.lives.LivesManager;
import com.borrowedlives.registry.ModRegistries;
import com.borrowedlives.soul.Requirement;
import com.borrowedlives.soul.SoulData;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Server-side checks of the rules in SPEC.md. Run with the gameTestServer Gradle run. */
public class BorrowedLivesTests {
    private static final DeferredRegister<Consumer<GameTestHelper>> FUNCTIONS =
            DeferredRegister.create(Registries.TEST_FUNCTION, BorrowedLives.MODID);
    private static final Map<String, Consumer<GameTestHelper>> TESTS = new LinkedHashMap<>();

    static {
        TESTS.put("new_player_starts_with_max_lives", BorrowedLivesTests::newPlayerStartsWithMaxLives);
        TESTS.put("real_death_costs_one_life", BorrowedLivesTests::realDeathCostsOneLife);
        TESTS.put("last_life_drops_soul_and_spectates", BorrowedLivesTests::lastLifeDropsSoulAndSpectates);
        TESTS.put("soul_cannot_be_damaged", BorrowedLivesTests::soulCannotBeDamaged);
        TESTS.put("altar_revives_when_requirement_is_paid", BorrowedLivesTests::altarRevivesWhenRequirementIsPaid);
        TESTS.put("wrong_item_is_not_taken", BorrowedLivesTests::wrongItemIsNotTaken);
        TESTS.put("soul_can_be_taken_back_with_progress", BorrowedLivesTests::soulCanBeTakenBackWithProgress);
        TESTS.put("stale_soul_is_rejected", BorrowedLivesTests::staleSoulIsRejected);
        TESTS.put("life_heart_restores_one_life_up_to_max", BorrowedLivesTests::lifeHeartRestoresOneLifeUpToMax);
        TESTS.put("shrine_generates_with_altar", BorrowedLivesTests::shrineGeneratesWithAltar);
        TESTS.put("data_files_load", BorrowedLivesTests::dataFilesLoad);
        TESTS.forEach((name, test) -> FUNCTIONS.register(name, () -> test));
    }

    public static void register(IEventBus modEventBus) {
        FUNCTIONS.register(modEventBus);
        modEventBus.addListener(BorrowedLivesTests::registerTests);
    }

    // Only fired when game tests are enabled, such as by the gameTestServer run.
    private static void registerTests(RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition<?>> environment = event.registerEnvironment(BorrowedLives.id("default"),
                new TestEnvironmentDefinition.AllOf(List.of()));
        for (String name : TESTS.keySet()) {
            event.registerTest(BorrowedLives.id(name), new FunctionGameTestInstance(
                    ResourceKey.create(Registries.TEST_FUNCTION, BorrowedLives.id(name)),
                    new TestData<>(environment, BorrowedLives.id("empty"), 100, 0, true)));
        }
    }

    private static final BlockPos CENTRE = new BlockPos(2, 1, 2);

    @SuppressWarnings("removal")
    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        // A player whose client has not finished loading cannot be hurt, and a mock never loads on its own.
        player.connection.markClientLoaded();
        player.setGameMode(GameType.SURVIVAL);
        player.snapTo(helper.absoluteVec(Vec3.atCenterOf(CENTRE)));
        return player;
    }

    private static void check(GameTestHelper helper, boolean condition, String message) {
        if (!condition) {
            helper.fail(message);
        }
    }

    private static ItemEntity findSoul(ServerPlayer owner) {
        List<ItemEntity> souls = owner.level().getEntitiesOfClass(ItemEntity.class,
                owner.getBoundingBox().inflate(4), entity -> {
                    SoulData data = entity.getItem().get(ModRegistries.SOUL_DATA);
                    return data != null && data.owner().equals(owner.getUUID());
                });
        return souls.isEmpty() ? null : souls.get(0);
    }

    /** Eliminates the player and returns the soul they dropped, picked up off the ground. */
    private static ItemStack eliminate(GameTestHelper helper, ServerPlayer player) {
        LivesManager.setLives(player, 0);
        ItemEntity entity = findSoul(player);
        check(helper, entity != null, "No soul was dropped on elimination");
        ItemStack soul = entity.getItem().copy();
        entity.discard();
        return soul;
    }

    private static AltarBlockEntity altar(GameTestHelper helper) {
        helper.setBlock(CENTRE, ModRegistries.ALTAR.get());
        return helper.getBlockEntity(CENTRE, AltarBlockEntity.class);
    }

    public static void newPlayerStartsWithMaxLives(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        check(helper, LivesManager.getLives(player) == Config.maxLives(), "New player should start at maxLives");
        helper.succeed();
    }

    public static void realDeathCostsOneLife(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        player.kill(helper.getLevel());
        check(helper, player.isDeadOrDying(), "Player should have died");
        check(helper, LivesManager.getLives(player) == Config.maxLives() - 1, "A death should cost exactly one life");
        check(helper, findSoul(player) == null, "No soul should drop while lives remain");
        helper.succeed();
    }

    public static void lastLifeDropsSoulAndSpectates(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        LivesManager.setLives(player, 1);
        LivesManager.onDeath(player);

        check(helper, LivesManager.getLives(player) == 0, "Lives should be 0");
        check(helper, player.gameMode.getGameModeForPlayer() == GameType.SPECTATOR, "Eliminated player should spectate");
        ItemEntity soul = findSoul(player);
        check(helper, soul != null, "A soul should drop on the final death");
        SoulData data = soul.getItem().get(ModRegistries.SOUL_DATA);
        check(helper, !data.revealed() && data.deposited() == 0, "A fresh soul should be unrevealed and unpaid");
        check(helper, LivesManager.isSoulCurrent(player.level().getServer(), data), "A fresh soul should be current");
        helper.succeed();
    }

    public static void soulCannotBeDamaged(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        LivesManager.setLives(player, 0);
        ItemEntity soul = findSoul(player);
        ServerLevel level = helper.getLevel();

        check(helper, soul.fireImmune(), "Soul should be immune to fire and lava");
        soul.hurtServer(level, level.damageSources().explosion(null, null), 100.0F);
        soul.hurtServer(level, level.damageSources().cactus(), 100.0F);
        soul.hurtServer(level, level.damageSources().lava(), 100.0F);
        check(helper, soul.isAlive(), "Soul should survive explosions, cactus and lava");
        helper.succeed();
    }

    public static void altarRevivesWhenRequirementIsPaid(GameTestHelper helper) {
        ServerPlayer dead = player(helper);
        ServerPlayer friend = player(helper);
        ItemStack soul = eliminate(helper, dead);
        AltarBlockEntity altar = altar(helper);

        altar.useItem(friend, soul);
        check(helper, soul.isEmpty(), "Placing the soul should take it from the hand");
        SoulData placed = altar.getSoul().get(ModRegistries.SOUL_DATA);
        check(helper, placed != null && placed.revealed(), "The altar should hold the soul and reveal its price");

        // Pay in two parts to cover partial offerings, when the price is more than one item.
        Requirement requirement = placed.requirement();
        int first = requirement.count() / 2;
        if (first > 0) {
            ItemStack part = new ItemStack(requirement.item(), first);
            altar.useItem(friend, part);
            check(helper, part.isEmpty(), "A partial offering should be consumed");
            check(helper, altar.getSoul().get(ModRegistries.SOUL_DATA).deposited() == first, "Progress should be recorded");
            check(helper, LivesManager.getLives(dead) == 0, "Player should stay dead until fully paid");
        }
        // Offer more than is owed: only the remainder should be taken.
        ItemStack rest = new ItemStack(requirement.item(), requirement.count() - first);
        rest.grow(requirement.item().getDefaultMaxStackSize() > rest.getCount() ? 1 : 0);
        int offered = rest.getCount();
        altar.useItem(friend, rest);

        check(helper, rest.getCount() == offered - (requirement.count() - first), "Only what is owed should be taken");
        check(helper, altar.getSoul().isEmpty(), "The soul should be consumed");
        check(helper, LivesManager.getLives(dead) == Config.livesOnRevive(), "Player should have livesOnRevive lives");
        check(helper, dead.gameMode.getGameModeForPlayer() != GameType.SPECTATOR, "Revived player should leave spectator");
        check(helper, dead.blockPosition().distManhattan(helper.absolutePos(CENTRE)) <= 2, "Revived player should be at the altar");
        helper.succeed();
    }

    public static void wrongItemIsNotTaken(GameTestHelper helper) {
        ServerPlayer dead = player(helper);
        ServerPlayer friend = player(helper);
        AltarBlockEntity altar = altar(helper);
        altar.useItem(friend, eliminate(helper, dead));

        Requirement requirement = altar.getSoul().get(ModRegistries.SOUL_DATA).requirement();
        ItemStack wrong = new ItemStack(requirement.item() == net.minecraft.world.item.Items.STICK
                ? net.minecraft.world.item.Items.FEATHER : net.minecraft.world.item.Items.STICK, 8);
        altar.useItem(friend, wrong);
        check(helper, wrong.getCount() == 8, "An item the altar did not ask for should not be taken");
        check(helper, LivesManager.getLives(dead) == 0, "Player should still be dead");
        helper.succeed();
    }

    public static void soulCanBeTakenBackWithProgress(GameTestHelper helper) {
        ServerPlayer dead = player(helper);
        ServerPlayer friend = player(helper);
        AltarBlockEntity altar = altar(helper);
        altar.useItem(friend, eliminate(helper, dead));

        friend.setShiftKeyDown(true);
        altar.useEmptyHanded(friend);
        check(helper, altar.getSoul().isEmpty(), "Sneak-use should take the soul off the altar");
        ItemStack returned = friend.getInventory().getNonEquipmentItems().stream()
                .filter(stack -> stack.has(ModRegistries.SOUL_DATA)).findFirst().orElse(ItemStack.EMPTY);
        check(helper, !returned.isEmpty(), "The soul should go to the player's inventory");
        check(helper, returned.get(ModRegistries.SOUL_DATA).revealed(), "The soul should stay revealed");
        helper.succeed();
    }

    public static void staleSoulIsRejected(GameTestHelper helper) {
        ServerPlayer dead = player(helper);
        ServerPlayer friend = player(helper);
        ItemStack oldSoul = eliminate(helper, dead);
        LivesManager.revive(dead);
        AltarBlockEntity altar = altar(helper);

        altar.useItem(friend, oldSoul);
        check(helper, altar.getSoul().isEmpty() && !oldSoul.isEmpty(), "A soul for a living player should be refused");

        // Dying again makes a new soul; the old one must stay worthless.
        ItemStack newSoul = eliminate(helper, dead);
        altar.useItem(friend, oldSoul);
        check(helper, altar.getSoul().isEmpty(), "A soul from an earlier death should be refused");
        altar.useItem(friend, newSoul);
        check(helper, !altar.getSoul().isEmpty(), "The current soul should be accepted");
        helper.succeed();
    }

    public static void lifeHeartRestoresOneLifeUpToMax(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack hearts = new ItemStack(ModRegistries.LIFE_HEART.get(), 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, hearts);

        hearts.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        check(helper, hearts.getCount() == 2, "A heart should not be used up at full lives");

        LivesManager.setLives(player, Config.maxLives() - 1);
        hearts.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        check(helper, LivesManager.getLives(player) == Config.maxLives(), "A heart should restore one life");
        check(helper, hearts.getCount() == 1, "Using a heart should consume it");
        helper.succeed();
    }

    public static void shrineGeneratesWithAltar(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(CENTRE);
        level.getServer().getCommands().performPrefixedCommand(
                level.getServer().createCommandSourceStack().withLevel(level).withSuppressedOutput(),
                "place structure borrowedlives:altar " + origin.getX() + " " + origin.getY() + " " + origin.getZ());

        // The shrine fills part of the chunk it was placed in, at the local ground height.
        ChunkPos chunk = ChunkPos.containing(origin);
        boolean found = BlockPos.betweenClosedStream(chunk.getMinBlockX(), origin.getY() - 12, chunk.getMinBlockZ(),
                chunk.getMaxBlockX(), origin.getY() + 12, chunk.getMaxBlockZ())
                .anyMatch(pos -> level.getBlockState(pos).is(ModRegistries.ALTAR.get())
                        && level.getBlockEntity(pos) instanceof AltarBlockEntity
                        && level.getBlockState(pos.below()).is(Blocks.CHISELED_STONE_BRICKS));
        check(helper, found, "Placing the structure should build a shrine with a working altar");
        helper.succeed();
    }

    public static void dataFilesLoad(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        check(helper, level.getServer().reloadableRegistries().getLootTable(Requirement.TABLE) != LootTable.EMPTY,
                "The revive requirement table should load");
        for (String recipe : List.of("life_heart", "altar_compass")) {
            check(helper, level.getServer().getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE, BorrowedLives.id(recipe))).isPresent(), "Missing recipe: " + recipe);
        }
        var structures = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        check(helper, structures.containsKey(BorrowedLives.id("altar")),
                "The altar structure should be registered");
        check(helper, structures.get(AltarCompassItem.ALTARS).map(tag -> tag.size() == 1).orElse(false),
                "The altar structure tag should contain the altar");
        helper.succeed();
    }
}
