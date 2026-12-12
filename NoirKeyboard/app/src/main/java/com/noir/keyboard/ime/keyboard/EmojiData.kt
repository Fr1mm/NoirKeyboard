package com.noir.keyboard.ime.keyboard

object EmojiData {
    const val PAGE_SIZE = 32

    private val ALL: List<String> = (
        "😀 😃 😄 😁 😆 😅 😂 🤣 🙂 😉 😊 😇 🥰 😍 🤩 😘 😗 😚 😋 😛 😜 🤪 😝 🤗 🤭 🤫 🤔 🤐 😐 😑 😶 😏 " +
        "😒 🙄 😬 😌 😔 😪 😴 😷 🤒 🤕 🤢 🥵 🥶 😵 🤯 🥳 😎 🤓 🧐 😕 😟 🙁 😮 😯 😲 😳 🥺 😦 😧 😨 😰 😥 " +
        "😢 😭 😱 😖 😣 😞 😓 😩 😫 🥱 😤 😡 😠 🤬 😈 💀 👍 👎 👌 ✌️ 🤞 🤟 🤘 👋 👏 🙌 🙏 💪 🤝 👀 🫶 ✍️ " +
        "❤️ 🧡 💛 💚 💙 💜 🖤 🤍 💔 ❣️ 💕 💞 💓 💗 💖 💘 🔥 ✨ ⭐ 🌟 💯 ✅ ❌ ❗ ❓ 🎉 🎁 🎂 🎵 🎶 ☀️ 🌙 " +
        "🌈 ☔ ❄️ 🌸 🌹 🍀 🐶 🐱 🐻 🦊 🐼 🐸 🐵 🦄 🐝 🦋 🍕 🍔 🍟 🍣 🍩 🍪 🍫 🍰 ☕ 🍵 🍺 🍷 🍾 🥂 ⚽ 🚗"
        ).split(" ").filter { it.isNotBlank() }

    val pageCount: Int get() = (ALL.size + PAGE_SIZE - 1) / PAGE_SIZE

    fun page(index: Int): List<String> {
        val p = index.coerceIn(0, pageCount - 1)
        return ALL.subList(p * PAGE_SIZE, minOf(ALL.size, (p + 1) * PAGE_SIZE))
    }
}
