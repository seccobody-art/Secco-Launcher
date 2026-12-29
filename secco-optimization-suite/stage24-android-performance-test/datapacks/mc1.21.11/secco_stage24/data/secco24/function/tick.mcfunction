# Scenario 1: camera_rotation. Fixed at 0 100 0, +1 degree yaw every 2 ticks (10 deg/s).
execute if score #active secco24 matches 1 if score #scenario secco24 matches 1 run scoreboard players add #phase secco24 1
execute if score #active secco24 matches 1 if score #scenario secco24 matches 1 if score #phase secco24 matches 2.. run scoreboard players set #phase secco24 0
execute if score #active secco24 matches 1 if score #scenario secco24 matches 1 if score #phase secco24 matches 0 run execute as @p[limit=1] at @s run tp @s ~ ~ ~ ~1 ~

# Scenario 2: new_chunk_loading. Move 1 block per tick along current facing (+X at start).
execute if score #active secco24 matches 1 if score #scenario secco24 matches 2 run execute as @p[limit=1] at @s run tp @s ^ ^ ^1

# Scenario 3: exploration. Move 1 block per tick and turn -90 degrees every 160 ticks.
execute if score #active secco24 matches 1 if score #scenario secco24 matches 3 run scoreboard players add #phase secco24 1
execute if score #active secco24 matches 1 if score #scenario secco24 matches 3 if score #phase secco24 matches 160.. run scoreboard players set #phase secco24 0
execute if score #active secco24 matches 1 if score #scenario secco24 matches 3 if score #phase secco24 matches 0 run execute as @p[limit=1] at @s run tp @s ~ ~ ~ ~-90 ~
execute if score #active secco24 matches 1 if score #scenario secco24 matches 3 run execute as @p[limit=1] at @s run tp @s ^ ^ ^1
