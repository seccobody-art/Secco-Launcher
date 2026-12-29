scoreboard players set #active secco24 0
scoreboard players set #scenario secco24 2
scoreboard players set #phase secco24 0
execute as @p[limit=1] run tp @s 10000 100 0 -90 0
scoreboard players set #active secco24 1
tellraw @a {"text":"[Secco Stage24] new_chunk_loading active: +X from 10000 100 0 at 20 blocks/s. Wait 60 s warm-up, then /seccobench start.","color":"green"}
