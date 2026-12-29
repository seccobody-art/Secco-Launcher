scoreboard players set #active secco24 0
scoreboard players set #scenario secco24 1
scoreboard players set #phase secco24 0
execute as @p[limit=1] run tp @s 0 100 0 0 20
scoreboard players set #active secco24 1
tellraw @a {"text":"[Secco Stage24] camera_rotation active at 0 100 0. Wait 60 s warm-up, then /seccobench start.","color":"green"}
