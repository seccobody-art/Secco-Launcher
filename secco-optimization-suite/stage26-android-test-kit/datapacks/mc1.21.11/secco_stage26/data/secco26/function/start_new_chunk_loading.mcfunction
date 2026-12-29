scoreboard players set #active secco26 0
scoreboard players set #scenario secco26 3
scoreboard players set #phase secco26 0
scoreboard players set #leg secco26 0
execute as @p[limit=1] run tp @s 10000 100 0 -90 0
scoreboard players set #active secco26 1
tellraw @a {"text":"[Secco Stage26] new_chunk_loading active: +X from 10000 100 0 at 20 blocks/s. Wait 60 s warm-up, then /seccobench start.","color":"green"}
