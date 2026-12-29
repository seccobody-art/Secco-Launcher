scoreboard players set #active secco26 0
scoreboard players set #scenario secco26 5
scoreboard players set #phase secco26 0
scoreboard players set #leg secco26 0
execute as @p[limit=1] run tp @s 20000 100 0 -90 0
scoreboard players set #active secco26 1
tellraw @a {"text":"[Secco Stage26] long_exploration active: square route from 20000 100 0, 20 blocks/s, turn every 8 s. Capture 300 s (minimum 180 s).","color":"green"}
