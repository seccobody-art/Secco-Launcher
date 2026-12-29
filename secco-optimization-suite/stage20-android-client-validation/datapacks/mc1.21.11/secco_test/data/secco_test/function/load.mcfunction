scoreboard objectives add secco_test dummy
scoreboard players set #mode secco_test 0
scoreboard players set #timer secco_test 0
tellraw @a {"text":"[Secco] Test datapack loaded. Set #mode: 0=off, 1=normal, 2=emitter, 3=stress","color":"aqua"}
