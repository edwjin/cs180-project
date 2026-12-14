# HOUSE RULES  
A turn based casino card battler on a 7x7 grid. Clear the 3 tables to beat the House. 

## Overview:  
Spades hit up close. Clubs hit from afar.  
Hearts heal. Diamonds shove.  
3 tables, 3 House opponents.  
The Bouncer charges at you each turn and likes close up fights.  
The Chip Slinger likes to run away and snipe you from afar.  
The Dealer plays just like you... with a few house advantages.  
Between each table is a perk shop where you can buy perks used for the rest of your run.  

## Requirements:  
Any recent JDK (Temurin works), no build tools needed

## Run the game:  
1. git clone https://github.com/edwjin/house-rules.git (first time)
2. cd house-rules
3. java Main.java

New version out? `git pull`, then run again. No unzip, no rebuild.

## Run the tests (~200):  
1. javac -cp junit-platform-console-standalone-1.14.3.jar *.java
2. java -jar junit-platform-console-standalone-1.14.3.jar execute -cp . --scan-class-path

## Controls:  
ARROWS / WASD - move (1 AP)
1-5 - select a card
SPACE - play the selected card
X - cycle a card (1 AP)
ENTER - end your turn
R - restart
0 - skip the current fight (for testers)

## Origin:  
Started as a class project for Purdue CS 180 (Fall 2026).

