import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Shop class
 * The fixed perk shop: all four perks are on offer, each can be bought at most
 * once, and buying deducts the price and applies the perk's effect to the
 * player. Window-free: no UI here.
 *
 * @author Edward Jin
 * @version December 2026
 */

class Shop {

    // The fixed list of all four perks on offer.
    private final List<Perk> perks;

    // The perks the player has bought so far (at most once each).
    private final Set<Perk> purchased;

    public Shop() {
        this.perks = new ArrayList<>();
        for (Perk p : Perk.values()) {
            this.perks.add(p);
        }
        this.purchased = EnumSet.noneOf(Perk.class);
    }

    // The fixed list of perks on offer (defensive copy).
    public List<Perk> getPerks() {
        return new ArrayList<>(perks);
    }

    // True when the given perk has already been bought.
    public boolean isPurchased(Perk perk) {
        return purchased.contains(perk);
    }

    /*
     * True only when the perk is unowned and the player can afford its price.
     */
    public boolean canBuy(Player player, Perk perk) {
        return !purchased.contains(perk) && player.getCoins() >= perk.getPrice();
    }

    /*
     * Buys the given perk: throws IllegalStateException when canBuy is false,
     * otherwise deducts exactly the price, records the perk, and applies its
     * effect to the player.
     */
    public void buy(Player player, Perk perk) {
        if (!canBuy(player, perk)) {
            throw new IllegalStateException(
                    "Cannot buy " + perk + ": already owned or unaffordable");
        }
        player.deductCoins(perk.getPrice());
        purchased.add(perk);
        player.applyPerk(perk);
    }
}
