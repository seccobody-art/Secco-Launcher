scoreboard players set #active secco26 0
scoreboard players set #scenario secco26 4
scoreboard players set #phase secco26 0
scoreboard players set #leg secco26 0
execute as @p[limit=1] run tp @s 30000 100 0 -90 0
scoreboard players set #active secco26 1
tellraw @a {"text":"[Secco Stage26] chunk_rebuild active: walk +X and teleport between 30000 100 0 and 30512 100 512 every 4 s. Wait 60 s warm-up, then /seccobench start.","color":"green"}
