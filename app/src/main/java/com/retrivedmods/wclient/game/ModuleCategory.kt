package com.retrivedmods.wclient.game

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.retrivedmods.wclient.R

enum class ModuleCategory(
    @DrawableRes val iconResId: Int,
    @StringRes val labelResId: Int,
    val displayName: String
) {

    Favorites(
        iconResId = R.drawable.toc_24px,
        labelResId = R.string.combat,
        displayName = "Favorites"
    ),
    Attack(
        iconResId = R.drawable.swords_24px,
        labelResId = R.string.combat,
        displayName = "Attack"
    ),
    Crystal(
        iconResId = R.drawable.view_in_ar_24px,
        labelResId = R.string.combat,
        displayName = "Crystal"
    ),
    Explosive(
        iconResId = R.drawable.manufacturing_24px,
        labelResId = R.string.combat,
        displayName = "Explosive"
    ),
    Defense(
        iconResId = R.drawable.public_24px,
        labelResId = R.string.combat,
        displayName = "Defense"
    ),
    Combat(
        iconResId = R.drawable.swords_24px,
        labelResId = R.string.combat,
        displayName = "Combat"
    ),
    Motion(
        iconResId = R.drawable.sprint_24px,
        labelResId = R.string.motion,
        displayName = "Motion"
    ),
    Visual(
        iconResId = R.drawable.view_in_ar_24px,
        labelResId = R.string.visual,
        displayName = "Visual"
    ),

    World(
        iconResId = R.drawable.public_24px,
        labelResId = R.string.world,
        displayName = "World"
    ),
    Misc(
        iconResId = R.drawable.toc_24px,
        labelResId = R.string.misc,
        displayName = "Misc"
    ),
    Config(
        iconResId = R.drawable.ic_settings,
        labelResId = R.string.config,
        displayName = "Config"
    ),
    Friends(
        iconResId = R.drawable.toc_24px,
        labelResId = R.string.friends,
        displayName = "Friends"
    ),
    Binds(
        iconResId = R.drawable.toc_24px,
        labelResId = R.string.binds,
        displayName = "Binds"
    ),

    ;

    companion object {
        private val map: Map<String, ModuleCategory> = buildMap {
            listOf("kiwi_killaura", "WAura", "Multi Aura", "RNK Aura", "Trigger Bot", "Head Lock",
                "EnemyHunter", "hitbox", "Auto Trap").forEach { put(it, Attack) }
            listOf("crystal_aura", "RNK Crystal", "RNK Crystal Max", "RNK Crystal Safe", "Crystal Smash")
                .forEach { put(it, Crystal) }
            listOf("bed_aura", "anchor_aura", "RNK Anchor", "RNK Anchor Safe", "anchor_helper").forEach { put(it, Explosive) }
            listOf("surround", "hole_fill", "RNK Guard", "Auto Totem", "RNK Totem", "Auto Armor", "anti_knockback", "anti_crystal",
                "Self Trap", "Self Cage").forEach { put(it, Defense) }
        }

        /** Categoria que se muestra en la GUI (separa Combat en Attack/Crystal/Explosive/Defense). */
        fun displayCategory(m: Module): ModuleCategory = map[m.name] ?: m.category
    }
}
