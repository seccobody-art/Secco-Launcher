scoreboard players set #active secco24 0
scoreboard players set #scenario secco24 3
scoreboard players set #phase secco24 0
execute as @p[limit=1] run tp @s 20000 100 0 -90 0
scoreboard players set #active secco24 1
tellraw @a {"text":"[Secco Stage24] exploration active: square route from 20000 100 0, 20 blocks/s, turn every 8 s. Wait 60 s warm-up, then /seccobench start.","color":"green"}
