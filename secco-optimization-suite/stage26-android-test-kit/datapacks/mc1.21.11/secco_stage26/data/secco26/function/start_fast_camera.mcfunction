scoreboard players set #active secco26 0
scoreboard players set #scenario secco26 2
scoreboard players set #phase secco26 0
scoreboard players set #leg secco26 0
execute as @p[limit=1] run tp @s 0 100 0 0 20
scoreboard players set #active secco26 1
tellraw @a {"text":"[Secco Stage26] fast_camera active at 0 100 0: yaw +15 deg per tick (300 deg/s). Wait 60 s warm-up, then /seccobench start.","color":"green"}
