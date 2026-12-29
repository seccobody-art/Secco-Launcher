# Scenario 1 (stationary): placed at 0 100 0 by start function, no movement and no camera change.

# Scenario 2 (fast_camera): fixed at 0 100 0, yaw +15 degrees every tick (300 deg/s).
execute if score #active secco26 matches 1 if score #scenario secco26 matches 2 run execute as @p[limit=1] at @s run tp @s ~ ~ ~ ~15 ~

# Scenario 3 (new_chunk_loading): move 1 block per tick along facing (+X at start).
execute if score #active secco26 matches 1 if score #scenario secco26 matches 3 run execute as @p[limit=1] at @s run tp @s ^ ^ ^1

# Scenario 4 (chunk_rebuild): walk +X and teleport between two far points every 80 ticks.
execute if score #active secco26 matches 1 if score #scenario secco26 matches 4 run scoreboard players add #phase secco26 1
execute if score #active secco26 matches 1 if score #scenario secco26 matches 4 if score #phase secco26 matches 80.. run scoreboard players set #phase secco26 0
execute if score #active secco26 matches 1 if score #scenario secco26 matches 4 if score #phase secco26 matches 0 run scoreboard players add #leg secco26 1
execute if score #active secco26 matches 1 if score #scenario secco26 matches 4 if score #leg secco26 matches 3.. run scoreboard players set #leg secco26 1
execute if score #active secco26 matches 1 if score #scenario secco26 matches 4 if score #leg secco26 matches 1 run execute as @p[limit=1] run tp @s 30000 100 0 -90 0
execute if score #active secco26 matches 1 if score #scenario secco26 matches 4 if score #leg secco26 matches 2 run execute as @p[limit=1] run tp @s 30512 100 512 -90 0
execute if score #active secco26 matches 1 if score #scenario secco26 matches 4 run execute as @p[limit=1] at @s run tp @s ^ ^ ^1

# Scenario 5 (long_exploration): move 1 block per tick and turn -90 degrees every 160 ticks.
execute if score #active secco26 matches 1 if score #scenario secco26 matches 5 run scoreboard players add #phase secco26 1
execute if score #active secco26 matches 1 if score #scenario secco26 matches 5 if score #phase secco26 matches 160.. run scoreboard players set #phase secco26 0
execute if score #active secco26 matches 1 if score #scenario secco26 matches 5 if score #phase secco26 matches 0 run execute as @p[limit=1] at @s run tp @s ~ ~ ~ ~-90 ~
execute if score #active secco26 matches 1 if score #scenario secco26 matches 5 run execute as @p[limit=1] at @s run tp @s ^ ^ ^1
