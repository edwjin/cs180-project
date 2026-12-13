/**
 * Perk class
 * The four shop perks. Each perk carries its price in coins. Window-free:
 * no UI here.
 *
 * @author Edward Jin
 * @version December 2026
 */

enum Perk {

    // Stepping onto a spike deals 1 damage instead of the default 3.
    SPIKE_BOOTS(3),
    // Reduces every hit the player takes by 1 (floored at 0).
    ARMOR(4),
    // Raises the hand cap from 4 to 5.
    BIGGER_HAND(4),
    // The first card cycle of each turn is free (costs 0 AP).
    CHEAP_CYCLE(5);

    private final int price;

    Perk(int price) {
        this.price = price;
    }

    public int getPrice() {
        return price;
    }
}
