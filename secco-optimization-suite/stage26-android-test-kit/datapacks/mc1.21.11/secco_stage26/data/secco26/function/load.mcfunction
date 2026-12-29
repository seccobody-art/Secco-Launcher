scoreboard objectives add secco26 dummy
scoreboard players set #active secco26 0
scoreboard players set #scenario secco26 0
scoreboard players set #phase secco26 0
scoreboard players set #leg secco26 0
tellraw @a {"text":"[Secco Stage26] Test datapack loaded. Run /function secco26:setup once. Then start_stationary | start_fast_camera | start_new_chunk_loading | start_chunk_rebuild | start_long_exploration. Stop with /function secco26:stop.","color":"aqua"}
