/**
 * Perk class
 * The shop perks: the original four assignment perks plus the six added with
 * the Dec 13 endless run (Edward's starter set, coin-priced so risk-grabbed
 * chips keep their job). Each perk carries its price in coins, a display
 * name, and a one-line effect summary so the shop screen is drawn straight
 * from this enum. Window-free: no UI here.
 *
 * @author Edward Jin
 * @version December 2026
 */

enum Perk {

    // Stepping onto a spike deals 1 damage instead of the default 3.
    SPIKE_BOOTS(3, "SPIKE BOOTS", "Spikes deal 1 damage instead of 3."),
    // Reduces every hit the player takes by 1 (floored at 0).
    ARMOR(4, "ARMOR", "Every hit you take deals 1 less damage."),
    // Raises the hand cap from 4 to 5.
    BIGGER_HAND(4, "BIGGER HAND", "Raise your hand cap from 4 to 5."),
    // The first card cycle of each turn is free (costs 0 AP).
    CHEAP_CYCLE(5, "CHEAP CYCLE", "Your first cycle each turn costs 0 AP."),
    // Raises max health by 4 and heals 4 immediately.
    IRON_HEART(4, "IRON HEART", "Raise max HP by 4 and heal 4 now."),
    // Raises max action points by 1.
    SECOND_WIND(8, "SECOND WIND", "Raise max AP by 1."),
    // Club shots lose 1 less damage to distance.
    LONG_BARREL(6, "LONG BARREL", "Clubs lose 1 less damage to distance."),
    // Diamonds shove one extra tile.
    HEAVY_SHOVE(5, "HEAVY SHOVE", "Diamonds shove one extra tile."),
    // Draw one extra card when a floor begins.
    EXTRA_POCKET(4, "SPADE UP SLEEVE", "Start every floor with a spade in hand."),
    // Coin pickups also heal 1.
    LUCKY_CHIPS(3, "LUCKY CHIPS", "Each coin you grab also heals 1.");

    private final int price;
    private final String displayName;
    private final String effectLine;

    Perk(int price, String displayName, String effectLine) {
        this.price = price;
        this.displayName = displayName;
        this.effectLine = effectLine;
    }

    public int getPrice() {
        return price;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getEffectLine() {
        return effectLine;
    }
}
