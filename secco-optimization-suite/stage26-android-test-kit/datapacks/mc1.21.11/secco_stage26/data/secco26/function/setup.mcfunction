scoreboard players set #active secco26 0
scoreboard players set #scenario secco26 0
scoreboard players set #phase secco26 0
scoreboard players set #leg secco26 0
time set 6000
weather clear
gamerule advance_time false
gamerule advance_weather false
gamerule spawn_mobs false
gamerule spawn_patrols false
gamerule spawn_wandering_traders false
gamerule random_tick_speed 3
gamerule spectators_generate_chunks true
difficulty peaceful
gamemode spectator @p
tellraw @a {"text":"[Secco Stage26] Setup done: time 6000, clear, no mob spawning, peaceful, spectator (chunk loading on).","color":"green"}
