Name: Edward Jin

Twist: A perk shop between each level with a fixed list of perks that can be bought once, with currency coming from playing.

This is the right size because it changes gameplay and user decisions in each level, namely with action points, damage, and the information they get. The tests can check that buying reduces currency, you can only buy what you can afford, you can only buy each once, and perks carry into the levels.

## Decomposition:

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


## Tour for the Grader:  
| Requirement | Where to see it |
|-------------|-----------------|
| Title screen | HOUSE RULES screen on launch |
| Win and lose screens | levels 1 + 2 win -> win message and payout; lose -> "YOU BUST" screen; level 3 win -> "YOU BEAT THE HOUSE" screen (win game) |
| Restart without closing | R key: if mid-run, restarts level; after final win or loss, resets everything and goes back to title screen |
| Statuses visible | HP/AP bars and Coins counter bottom left; enemy bars top right; stage n/3 top left |
| Player controls | Arrows; 1 tile per AP; tables and grid edges block player |
| Opponents | Bouncer, charge and close up fighting; Slinger, snipe and run away; Dealer plays the shared deck |
| Things in world | tables block movement; spikes deal 3 damage; chips used in the shop |
| Stages | 1-3; each has own layout and enemy; press 0 to defeat current enemy (grader skip key) |
| Recognizable pictures | drawn pixel art for all 4 characters, as well as tables/spikes/chips |
| Animated opponents | Player and slinger have walk cycles, Bouncer has dash frame; all characters rotate based with movement |
| Tests | 203 tests (javac -cp junit-platform-console-standalone-1.14.3.jar *.java, java -jar junit-platform-console-standalone-1.14.3.jar execute -cp . --scan-class-path) |
| Twist | perk shop after stages 1-2; buy with 1-4 keys, ENTER to continue, perks stay throughout run |

### Entry 1 — Decomposition review
Prompt(s): I asked the agent to take a look at the current code and my decomposition table. I asked it to identify ordering problems, missing steps, or incorrect oracles it could find. 
Result: there was no code diff, the agent pointed out ordering or oracle problems in my original table. I judged each point and took the criticisms that I found to be valid, but also rejected some that I felt like were not an issue. For example it said that 2 rows that work on the same feature were too far apart, but it was intentional because they had varying depth. I then rewrote the table into the current 23 row table. 
Verified by: each row built on files from a previous row without reordering. 
Went wrong:  knowledge gap. My first ordering had steps depending on things that did not exist yet. I had the agent check the plan before coding, and then decided on each point myself. 

### Entry 2 — Card UI
Prompt(s):   In my original prompt I asked for the agent to build the card ui, with 2 strips at the top and bottom of the playing board that would hold the cards. I said that the cards should be in the middle of the BOARD, then contradicted myself in the acceptance statement by saying success looked like the cards being in the middle of the STRIP. I caught and fixed this before sending. Then, I sent a ui polish prompt that asked it to thicken lines in my grid, but I did not name which of the three border layers I meant, and the agent did not guess right. It took another prompt to fix it. 
Result:      The first diff was accepted, the wooden strips and card visualizations were added, backend untouched. The polish diff was accepted, but my line thicken request wasn't specific enough and the agent didn't guess everything I wanted, had to prompt again. 
Verified by: I ran Main.java, tested the acceptance features from my prompt. 
Went wrong:  spec gap, I first had a contradiction that I caught, and next I gave ambiguous feedback where the agent had to guess. From that mistake, I specified visual changes with the layer and numbers so the agent had less to guess. 

### Entry 3 — Grey starts
Prompt(s):   I prompted zoo to fix a previous design issue I had. I asked it to guaruntee the starting hand has at least one club using a position biased swap in the deal. Everything else was told to stay unchanged. 
Result:       accepted. It added ensureOpeningClub and one file beyond the prompt, a small package private saem on Deck, which I decided was justified and kept. Test suite green. 
Verified by: I verified by playing. I originally encountered the problem when I kept hitting openings with no playable cards, because at spawn only clubs work. After doing the math taht around 30% of 4 card deals contain no club, I decided to prompt this fix. 
Went wrong:  a spec gap in my own design, which I found by playtesting and seeing how the player would feel. After finding the issue, I weighed 3 fixes, a re deal button, closer spawns, and the guarantee, and I chose the third because it changed the least. 

### Entry 4 — Ed sizing
Prompt(s):   I had 3 rounds of prompts, first I used a pack() pattern and tried to shorten my window to fit Ed without making it resizable. Then I read the Ed discussion and saw someone else with the same issue using linear scaling, which I prompted zoo to implement. Finally, with linear scaling, I had zoo undo my first window shorten to keep my original ratios. 
Result:      3 accepted diffs. The final state is scale = height/1000 * original constants. window becomes centered and scales correctly. 
Verified by: running the game in Ed and checking that the window fits everything. I caught the original issue when uploading to Ed and running the game. 
Went wrong:  scaffold/environment and spec gap. The frame size differ based on the machine, and a spec gap in prompt 2 where I just said to scale it without a reference, so it used the shortened window ratios instead of my intended original. I verfied in Ed and also specifically said the scale afterwards. 

### Entry 5 — Bouncer AI (rejected diff)
Prompt(s):   The prompt asked for the bouncer AI as I had planned it. During each turn, it would do nothing while dead, attack for 5 at orthogonal 1 tile range, spends 3 AP per turn, and would telegraph it's charge with yellow tiles. The charge was described very minimally and not specifically, just saying it dashes 2 tiles to get to the player. A second prompt was needed, which gave the specifics of always dashing 2 tiles no matter the distance, as well as always dashing at the beignning of the turn. 
Result:      First diff was rejected. The agent inferred the meaning of the charge, which would only go 2 tiles if far enough, and 1 tile if it only needs 1 to get to the player. The agent built the tests around its inferred charge, so all tests passed green. The second diff fixed previous issues, was accepted. 
Verified by:    Reading the diff along with the bullets I wrote for design. 
Went wrong:   spec gap. I was not specific enough in my prompt, which didn't have all the components of my planning spec. After reviewing and correcting my original prompt, I made sure to refer to my planning spec more for the rest of my prompts. 

### Entry 6 — level 3 enemy AI
Prompt(s):   The dealer was fully designed before prompting. It has a hand of 6 face up, draws from the shared deck, fixed card playing priiority, 26 HP. It started as 1 prompt containing the entire dealer, but had to be broken into a chain of 5 prompts. 
Result:      Accepted in piecies. After breaking into small parts, each one was ran successfully, reviewed, and accepted. The order of code parts was enemy card effects, helpers, card playing order, visualizing on the panel, face up hand rendering. 
Verified by:    a full playtest all the way to level 3. The previous tests also all stayed green throughout. 
Went wrong:   capability limit. At this point I was using qwen3-small, and teh smaller context window kept dying midtask. What I did was split the row into 5 mini tasks with a checkpoint commit between each one. If a prompt stalled twice, I split it smaller. I also pasted it's own reasoning from the "thinking" into new tasks, especially when it designed an implementation, then died before actually implementing. After this, I continued implementing the rule of if it stalls twice, split the prompt into smaller parts. 

### Entry 7 — Final checks and polish
Prompt(s):   My friend played the game fresh, I turned the feedback into 2 polish prompts. One was for HUD and shop text clarity(turn indicator, hint on buying perks, clearer wording for perks), and the other was floating combat numbers (red when damaged, green when healed).
Result:      Both accepted. The agent followed my prompts clearly and the fixes should help clarity for the grader. 
Verified by:    My final checks row's oracle was running it, so I verified by running the game with someone who has never seen it, which produced the feedback. After fixes I reran the full game. 
Went wrong:   Nothing went wrong in the agent process, but the gaps were design gaps that I couldn't see because I was the one who made the game. After the fixes I asked for another playthrough, which went better. 


## Credits:  
Pixel art drawn in Piskelapp.  
Graphics2D drawn in code with qwen3/qwen3-small.  
Agentic coding with qwen3/qwen3-small using Zoo Code.  