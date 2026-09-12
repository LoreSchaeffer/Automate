var timer = 0;

function onTick() {
    timer++;

    // Logs to the server console every 200 ticks (10 seconds)
    if (timer % 200 === 0) {
        api.log("Default script is successfully ticking on the server!");
    }
}