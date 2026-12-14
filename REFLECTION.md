# Reflection - Entry 3 Grey starts  
The part of the game I was working on was the deck, hand and drawing mechanics.  
The logic was that at spawn, the player can only play one type of card, which are clubs.  
The original design dealt 4 random cards with no suit guarantee, which led to a lot of dead hands. 


## Prompt (full prompts below):  
Original row 6 prompt:  
With the deck created, I asked for the drawing logic at the start of the game and at the beginning of turns. "every turn, you draw 2 cards, but if this exceeds 4 cards, dont overdraw"  

Row 10b fix prompt:  
I asked for a guaranteed club for the deal at the start of a stage. Everything else would stay the same, like draws mid game. "after dealing the 4 cards, if none is a club, take the first club from the draw pile, swap it with the first card of the hand". To make sure the deck stayed the same: "bias position, not contents". 


## Diff:  
I accepted the fix prompt's diff. It created a function in Player.java called ensureOpeningClub, as well as 6 tests in the new file StartHandTest.java. It's implementation used Deck.swapFirstMatch, which, if the starting hand had no clubs, would swap it with the first club in the deck. In the files I asked it to freeze and not touch, it added a header comment for future prompts to not touch it as well. The implementation matched my described mechanism. There was an unasked change, which was the implementation editted one extra file, which I reviewed and kept because the design justified it. 


## How I verified:  
The original issue was in row 6, and this issue was not identified until row 10. This was because as a backend design issue, I could only identify it by playtesting, when all of the matching UI was in place, which happened in row 10. After playtesting, I did the math that in around 30% of hands with the standard deck, there would be no club which is a dead hand. After fix, I restarted the game a bunch of times to make sure there was always at least one playable card in the starting hand. 


## What failed and why + what I did:  
The issue was in my design, not prompt or Zoo implementation. The dead hand was something I overlooked in my original planning, which only came up in playtesting when I realized starting with a dead hand and having to manually cycle it out kind of sucked. This is a spec gap, as I handed the flawed design to Zoo, which it implemented correctly.  

After identifying the issue, I weighed 3 fixes. I could add a redeal button so the player chooses when they want a new hand, I could make spawns closer so that all attacking cards would be usable, or I could do the guaranteed club. I thought that the last option was the truest to my design and changed the least, so that's what I went with. 


## What I would do differently:  
I would need to plan better and think more ahead of time. This would be avoided if I thought about my starting hand design, as the math is doable and conceptually makes sense, before the playtest. 


## Supplements (full prompts that didn't fit word count): 
Original row 6 prompt:  
read the codebase. continue card logic. the player file has a hand of 4. there should be a constant max hand size of 4. an accessor should return a copy, like getdiscardpile. use the player class for this. gamepanel deals with the initial deal at construction, via a player method. a tthe start of the game, 4 cards from the shared deck should be dealed. every turn, you draw 2 cards, but if this exceeds 4 cards, dont overdraw. if hand is 4, draw 0. if hand is 3, draw 1. anything else draw 2. cycling costs 1 action point, and takes a card out of the hand. you can track this by index. teh cycled card is discarded to the face up discard pile, and 1 replacement is drawn from the top. cycling at 0 ap does nothing. nothing constructs the deck yet. gamepanel constructs it and passes it as a parameter, imitate move(board). the key handler will need access to it. thats the only gamepanel change allowed.  create a startturn function which performs the capped draw. deck api should be untouched. create tests, including the initial deal, the cap cases, cycle behavior, cycle at 0 ap, hand + draw+ discard add up to 52 after a cycle. logic window dree, gamepanel change limited to constructing the deck and passing it, frozen tests untouched, new test file, no card rendering, no features not described. sucess is when the test  commands run green, game is visually unchanged, runs with hava Main.java 


Row 10b fix prompt:  
the player's stage-start deal guarantees at least one club, so the opening hand always has one playable card at spawn. Mid-game draws are untouched.after dealing the 4 cards, if none is a club, take the first club from the draw pile, swap it with the first card of the hand (that card goes into the draw pile where the club was). The deck stays 52 unique cards, bias position, not contents. The enemy's deal is unchanged.edit player.java, and add a new StartHandTest.java. freeze PlayFlowTest.java. add some tests including across many seeds, thes tarting hand always contains a club, all 52 cards still accounted for at all times, enemy deal unaffected. no changes to draw rules cycling, anything midgame, nothign not specified. success is a green suite and game runs as before, every start shows at least one undimmed card 