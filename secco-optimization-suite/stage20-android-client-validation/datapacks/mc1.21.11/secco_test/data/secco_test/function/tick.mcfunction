scoreboard players add #timer secco_test 1
execute if score #mode secco_test matches 1.. at @p[limit=1] run particle minecraft:flame ~ ~1 ~ 1.0 1.0 1.0 0.02 80 force
execute if score #mode secco_test matches 3.. at @p[limit=1] run particle minecraft:smoke ~ ~1 ~ 1.0 1.0 1.0 0.02 60 force
execute if score #mode secco_test matches 3.. if score #timer secco_test matches 5.. run scoreboard players set #timer secco_test 0
execute if score #mode secco_test matches 2 if score #timer secco_test matches 10.. run scoreboard players set #timer secco_test 0
execute if score #mode secco_test matches 2.. if score #timer secco_test matches 0 run item replace entity @p[limit=1] weapon.offhand with minecraft:totem_of_undying
execute if score #mode secco_test matches 2.. if score #timer secco_test matches 0 run damage @p[limit=1] 1000 minecraft:magic
