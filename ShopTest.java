import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

/**
 * ShopTest class
 * Behavior tests for the perk shop backend: the fixed list of four perks with
 * their prices, canBuy gating on ownership and affordability, buy deducting
 * exactly the price, a second buy of the same perk throwing, an unaffordable
 * buy throwing and spending nothing, and each perk's effect being measurable
 * on the player (armor makes a 5-damage hit deal 4, boots make a spike deal 1,
 * bigger hand deals 5 cards, cheap cycle makes the first cycle of a turn cost
 * 0 AP and the second cost 1). All tests run window-free: they only use Shop,
 * Perk, Player, Deck, Board, and Card, never GamePanel or any Swing component.
 *
 * @author Edward Jin
 * @version December 2026
 */
class ShopTest {

    // The shop lists exactly the ten perks (the assignment four plus the six
    // added with the Dec 13 endless run - amended Dec 13).
    @Test
    void shopOffersExactlyTheTenPerks() {
        Shop shop = new Shop();

        assertEquals(10, shop.getPerks().size());
        assertTrue(shop.getPerks().contains(Perk.SPIKE_BOOTS));
        assertTrue(shop.getPerks().contains(Perk.ARMOR));
        assertTrue(shop.getPerks().contains(Perk.BIGGER_HAND));
        assertTrue(shop.getPerks().contains(Perk.CHEAP_CYCLE));
        assertTrue(shop.getPerks().contains(Perk.IRON_HEART));
        assertTrue(shop.getPerks().contains(Perk.SECOND_WIND));
        assertTrue(shop.getPerks().contains(Perk.LONG_BARREL));
        assertTrue(shop.getPerks().contains(Perk.HEAVY_SHOVE));
        assertTrue(shop.getPerks().contains(Perk.EXTRA_POCKET));
        assertTrue(shop.getPerks().contains(Perk.LUCKY_CHIPS));
    }

    // All ten prices are pinned (the six newcomers amended in Dec 13).
    @Test
    void perkPricesArePinned() {
        assertEquals(3, Perk.SPIKE_BOOTS.getPrice());
        assertEquals(4, Perk.ARMOR.getPrice());
        assertEquals(4, Perk.BIGGER_HAND.getPrice());
        assertEquals(5, Perk.CHEAP_CYCLE.getPrice());
        assertEquals(4, Perk.IRON_HEART.getPrice());
        assertEquals(8, Perk.SECOND_WIND.getPrice());
        assertEquals(6, Perk.LONG_BARREL.getPrice());
        assertEquals(5, Perk.HEAVY_SHOVE.getPrice());
        assertEquals(4, Perk.EXTRA_POCKET.getPrice());
        assertEquals(3, Perk.LUCKY_CHIPS.getPrice());
    }

    // canBuy is true when the perk is unowned and the player can afford it.
    @Test
    void canBuyIsTrueWhenUnownedAndAffordable() {
        Shop shop = new Shop();
        Player player = new Player();
        player.addCoins(3);

        assertTrue(shop.canBuy(player, Perk.SPIKE_BOOTS));
    }

    // canBuy is false when the player cannot afford the perk.
    @Test
    void canBuyIsFalseWhenUnaffordable() {
        Shop shop = new Shop();
        Player player = new Player();
        player.addCoins(2); // SPIKE_BOOTS costs 3

        assertFalse(shop.canBuy(player, Perk.SPIKE_BOOTS));
    }

    // canBuy is false once the perk has been bought.
    @Test
    void canBuyIsFalseWhenAlreadyOwned() {
        Shop shop = new Shop();
        Player player = new Player();
        player.addCoins(10);

        shop.buy(player, Perk.SPIKE_BOOTS);

        assertFalse(shop.canBuy(player, Perk.SPIKE_BOOTS));
        assertTrue(shop.isPurchased(Perk.SPIKE_BOOTS));
    }

    // buy deducts exactly the perk's price from the player's coins.
    @Test
    void buyDeductsExactlyThePrice() {
        Shop shop = new Shop();
        Player player = new Player();
        player.addCoins(10);

        shop.buy(player, Perk.CHEAP_CYCLE);

        assertEquals(10 - Perk.CHEAP_CYCLE.getPrice(), player.getCoins());
    }

    // Buying the same perk a second time throws IllegalStateException.
    @Test
    void buyingTheSamePerkTwiceThrows() {
        Shop shop = new Shop();
        Player player = new Player();
        player.addCoins(10);

        shop.buy(player, Perk.ARMOR);

        assertThrows(IllegalStateException.class, () -> shop.buy(player, Perk.ARMOR));
    }

    // An unaffordable buy throws and spends nothing.
    @Test
    void unaffordableBuyThrowsAndSpendsNothing() {
        Shop shop = new Shop();
        Player player = new Player();
        player.addCoins(4); // CHEAP_CYCLE costs 5

        assertThrows(IllegalStateException.class, () -> shop.buy(player, Perk.CHEAP_CYCLE));

        assertEquals(4, player.getCoins());
        assertFalse(shop.isPurchased(Perk.CHEAP_CYCLE));
    }

    // A successful buy records the perk as purchased.
    @Test
    void buyRecordsThePerkAsPurchased() {
        Shop shop = new Shop();
        Player player = new Player();
        player.addCoins(4);

        shop.buy(player, Perk.ARMOR);

        assertTrue(shop.isPurchased(Perk.ARMOR));
    }

    // --- Perks' measurable effects on the player ---

    // ARMOR: a 5-damage hit deals only 4 (damage reduction of 1, floored at 0).
    @Test
    void armorMakesFiveDamageHitDealFour() {
        Shop shop = new Shop();
        Player player = new Player();
        player.addCoins(4);

        shop.buy(player, Perk.ARMOR);
        player.takeDamage(5);

        assertEquals(Player.MAX_HEALTH - 4, player.getHealth());
    }

    // Without ARMOR the same hit deals the full 5 (default reduction is 0).
    @Test
    void withoutArmorFiveDamageHitDealsFive() {
        Player player = new Player();

        player.takeDamage(5);

        assertEquals(Player.MAX_HEALTH - 5, player.getHealth());
    }

    // SPIKE_BOOTS: stepping onto a spike deals 1 instead of the default 3.
    @Test
    void spikeBootsMakeSpikeDealOneDamage() {
        Shop shop = new Shop();
        Player player = new Player();
        player.addCoins(3);

        shop.buy(player, Perk.SPIKE_BOOTS);

        Board board = new Board();
        board.setTile(6, 3, Board.TileType.SPIKE);
        player.move(board, 1, 0);

        assertEquals(Player.MAX_HEALTH - 1, player.getHealth());
    }

    // Without SPIKE_BOOTS the same spike step deals the default 3.
    @Test
    void withoutBootsSpikeDealsThreeDamage() {
        Player player = new Player();

        Board board = new Board();
        board.setTile(6, 3, Board.TileType.SPIKE);
        player.move(board, 1, 0);

        assertEquals(Player.MAX_HEALTH - 3, player.getHealth());
    }

    // BIGGER_HAND: the initial deal fills the hand to 5 cards (cap raised).
    @Test
    void biggerHandDealsFiveCards() {
        Shop shop = new Shop();
        Player player = new Player();
        player.addCoins(4);

        shop.buy(player, Perk.BIGGER_HAND);
        Deck deck = new Deck(new Random(11));
        player.dealInitialHand(deck);

        assertEquals(5, player.getHand().size());
    }

    // Without BIGGER_HAND the initial deal still fills the hand to 4.
    @Test
    void withoutBiggerHandDealsFourCards() {
        Deck deck = new Deck(new Random(11));
        Player player = new Player();

        player.dealInitialHand(deck);

        assertEquals(4, player.getHand().size());
    }

    // CHEAP_CYCLE: the first cycle of a turn costs 0 AP, the second costs 1.
    @Test
    void cheapCycleMakesFirstCycleFreeAndSecondCostOne() {
        Shop shop = new Shop();
        Player player = new Player();
        player.addCoins(5);
        Deck deck = new Deck(new Random(13));
        player.dealInitialHand(deck); // full 4-card hand, 3 AP

        shop.buy(player, Perk.CHEAP_CYCLE);
        player.startTurn(deck); // resets firstCycleFree, draws up to the cap

        int apBefore = player.getActionPoints();
        player.cycle(deck, 0); // first cycle this turn: free
        assertEquals(apBefore, player.getActionPoints());

        player.cycle(deck, 0); // second cycle this turn: costs 1
        assertEquals(apBefore - 1, player.getActionPoints());
    }

    // Without CHEAP_CYCLE every cycle costs 1 AP.
    @Test
    void withoutCheapCycleEveryCycleCostsOne() {
        Deck deck = new Deck(new Random(13));
        Player player = new Player();
        player.dealInitialHand(deck);

        int apBefore = player.getActionPoints();
        player.cycle(deck, 0);
        assertEquals(apBefore - 1, player.getActionPoints());
        player.cycle(deck, 0);
        assertEquals(apBefore - 2, player.getActionPoints());
    }

    // The cheap-cycle freebie resets each turn: after a new startTurn the
    // first cycle is free again.
    @Test
    void cheapCycleFreebieResetsEachTurn() {
        Shop shop = new Shop();
        Player player = new Player();
        player.addCoins(5);
        Deck deck = new Deck(new Random(17));
        player.dealInitialHand(deck);

        shop.buy(player, Perk.CHEAP_CYCLE);
        player.startTurn(deck);
        player.cycle(deck, 0); // uses the free cycle
        int afterFirst = player.getActionPoints();

        player.startTurn(deck); // new turn: firstCycleFree reset
        player.cycle(deck, 0); // free again
        assertEquals(afterFirst, player.getActionPoints());
    }
}
