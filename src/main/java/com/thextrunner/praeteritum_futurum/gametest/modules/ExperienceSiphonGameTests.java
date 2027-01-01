package com.thextrunner.praeteritum_futurum.gametest.modules;

import com.thextrunner.praeteritum_futurum.item.custom.ExperienceSiphonItem;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** GameTests for Experience Siphon XP threshold conversion and integer saturation. */
@PrefixGameTestTemplate(false)
public class ExperienceSiphonGameTests {
    private static final String TEST_TEMPLATE = "ruined_outpost";
    private static final String TEST_NAMESPACE = "praeteritum_futurum";

    /** Creates the GameTest suite instance. */
    public ExperienceSiphonGameTests() {
    }

    /** Checks cumulative XP values across formula boundaries and saturation at the integer limit.
     *
     * @param helper GameTest access and assertions
     */
    @GameTest(template = TEST_TEMPLATE, templateNamespace = TEST_NAMESPACE)
    public static void experienceSiphonConvertsLevelThresholdsAndSaturatesOnlyPastIntRange(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        int[][] levelTotals = {
                {15, 315},
                {16, 352},
                {30, 1_395},
                {31, 1_507},
                {21_800, 2_135_039_720},
                {21_863, 2_147_407_943}
        };

        for (int[] levelTotal : levelTotals) {
            player.experienceLevel = levelTotal[0];
            player.experienceProgress = 0.0F;
            int actual = ExperienceSiphonItem.getCurrentExperiencePoints(player);
            if (actual != levelTotal[1]) {
                helper.fail("Siphon XP conversion at level " + levelTotal[0] + " should be " + levelTotal[1]
                        + " points, got " + actual);
                return;
            }
        }

        player.experienceLevel = 21_863;
        player.experienceProgress = 1.0F;
        if (ExperienceSiphonItem.getCurrentExperiencePoints(player) != Integer.MAX_VALUE) {
            helper.fail("Siphon XP conversion should saturate when level progress exceeds the integer XP range");
            return;
        }

        player.experienceLevel = 21_864;
        player.experienceProgress = 0.0F;
        if (ExperienceSiphonItem.getCurrentExperiencePoints(player) != Integer.MAX_VALUE) {
            helper.fail("Siphon XP conversion should saturate once the level total exceeds the integer XP range");
            return;
        }
        helper.succeed();
    }
}