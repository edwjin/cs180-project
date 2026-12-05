Name: Edward Jin

Twist: A perk shop between each level with a fixed list of perks that can be bought once, with currency coming from playing.

This is the right size because it changes gameplay and user decisions in each level, namely with action points, damage, and the information they get. The tests can check that buying reduces currency, you can only buy what you can afford, you can only buy each once, and perks carry into the levels.

Decomposition:

| # | Step | Oracle |
|---|------|--------|
| 1 | Board with player token, tables, spikes, coins, placeholder sprites | eyes |
| 2 | Movement with Action Points, bounds, solid tile blocking | eyes + run |
| 3 | Set up health and coins | test |
| 4 | Spike damage rules | test |
| 5 | Deck: draw, discard, reshuffle backend only | test |
| 6 | Hand of 4, 3 AP per turn, cycle for 1 AP backend only | test |
| 7 | UI for cards | eyes |
| 8 | enemy class, (position + hp, no ai) | test |
| 9 | Card effects: melee, ranged with distance falloff, heal, shove with tier values | test |
| 10 | selecting and playing cards user flow | test + eyes |
| 11 | Twist part 1: perk shop backend | test |
| 12 | Level 1 enemy AI | test |
| 13 | Win, lose, restart | run  + test |
| 14 | Title screen, HUD, win and lose screens | eyes |
| 15 | UI to connect pages (title, game, shop, win or lose) | run |
| 16 | Stages 2 and 3, skip key | eyes + run |
| 17 | Twist part 2: Screen between levels and perk shop UI | eyes |
| 18 | Level 2 enemy AI | test |
| 19 | Level 3 enemy AI | test |
| 20 | Twist part 3: perk effects | test |
| 21 | Twist part 4: perks carry over | test |
| 22 | Sprites and animation | eyes |
| 23 | README, tour, final checks | run |