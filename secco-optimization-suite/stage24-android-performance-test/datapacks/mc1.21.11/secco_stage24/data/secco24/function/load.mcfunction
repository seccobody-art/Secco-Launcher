scoreboard objectives add secco24 dummy
scoreboard players set #active secco24 0
scoreboard players set #scenario secco24 0
scoreboard players set #phase secco24 0
tellraw @a {"text":"[Secco Stage24] Test datapack loaded. Run /function secco24:setup once. Then /function secco24:start_camera | start_chunkload | start_explore. Stop with /function secco24:stop.","color":"aqua"}
