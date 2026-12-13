# Reflection - Entry 4 Ed sizing  

This chain of prompts came from my submission 1.  
I found out when running my game for the first time in Ed that it gets cut off due to the window size.  
This led to a bug that took 6 prompts and a diagnostic pass because it was only in Ed.  

## Prompts Key Parts:  
Prompt 1 (summary): I saw the window was too tall for Ed, I asked Zoo to shorten  
the window manually by about 100 pixels.  
Prompt 2 (key parts): Make the layout scale linearly with the panel size instead of fixed pixel constants:  
Get STRIP_H from the height, card dimensions from the strip height,  
and scale the card fonts, corner glyphs, and pads proportionally. Keep the dynamic anchoring. Rendering only, no logic or test changes. In Main: calculate the available screen  
area with GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds(). Use the  
current window ratios as reference.  
Prompt 3: Recalibrate the scaling to the original 1000px-tall design. Define scale = getHeight() / 1000.0 and derive every layout value by multiplying the original constants: strip height 200, card 108×156, gap 16, corner arc 16, pad 10, rank font 22, corner glyph 18, pile count font 20, caption font 12, SELECT_RAISE 12, stats/enemy-HP font 16, draw-pile stack offset 4. Keep the MIN_FONT floors. Success means at height 1000 the layout must reproduce the original design exactly. At 900 it's the original at 0.9×.
Prompt 4 (summary): Made the screen fixed at 800x900, with resizable true. This was soon superseded as it was initialized too big.  
I asked for a temporary diagnostic measure to get the size of the window in Ed.  
Prompt 5 (summary): I asked for the window to start at the size of the Ed window. However, does not grow after launch.   
Prompt 6 (summary): Asked for a 1 second timer that changes window based on environment window.  

## Diff excerpt:  

## How I verified:  
After each prompt, I checked the window and game size by running java Main.java in both VS code and Ed. I tried looking at the starting window, size after resizing the window, and dragging the corner of the game in Ed. 
## What failed and why:  
