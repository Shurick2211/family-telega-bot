#!/data/data/com.termux/files/usr/bin/sh
# Load the Termux environment so that java and the tools are on the path
export PREFIX=/data/data/com.termux/files/usr
export PATH=$PREFIX/bin:$PATH

exec 2>&1

# Prevent Android Doze/CPU sleep from freezing the JVM (and its @Scheduled
# threads) once the screen turns off. Requires the Termux:API app + package
# (`pkg install termux-api`).
if command -v termux-wake-lock >/dev/null 2>&1; then
  termux-wake-lock
fi

# Go to the directory of the start script
cd /data/data/com.termux/files/home/storage/project

# Run the start script (exec hands control over to runit)
exec bash start.sh