scoreboard players set #active secco26 0
scoreboard players set #scenario secco26 1
scoreboard players set #phase secco26 0
scoreboard players set #leg secco26 0
execute as @p[limit=1] run tp @s 0 100 0 0 20
scoreboard players set #active secco26 1
tellraw @a {"text":"[Secco Stage26] stationary active at 0 100 0 (no movement). Wait 60 s warm-up, then /seccobench start.","color":"green"}
