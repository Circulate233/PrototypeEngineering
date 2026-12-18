package com.circulation.prototype_eng.integration.ftb;

import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.identity.MachineOwnership;
import com.circulation.prototype_eng.api.network.NetworkRuntime;
import com.circulation.prototype_eng.api.team.OwnerTeamResolution;
import com.circulation.prototype_eng.api.team.OwnerTeamResolutionStatus;
import com.circulation.prototype_eng.api.team.OwnerTeamResolver;
import com.circulation.prototype_eng.api.team.OwnerTeamType;
import com.feed_the_beast.ftblib.lib.data.ForgePlayer;
import com.feed_the_beast.ftblib.lib.data.ForgeTeam;
import com.feed_the_beast.ftblib.lib.data.TeamType;
import com.feed_the_beast.ftblib.lib.data.Universe;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Direct FTBLib 1.12.2 adapter bound to one actual server session.
 */
@SuppressWarnings("unused") // Server hosts construct this adapter explicitly and pass it to NetworkPlanner.capture.
public final class FtbOwnerTeamResolver implements OwnerTeamResolver {
    private static final String SINGLEPLAYER_TEAM_NAME = "singleplayer";
    private final MinecraftServer server;

    public FtbOwnerTeamResolver(MinecraftServer server) {
        this.server = server;
    }

    /**
     * The built-in integrated-server team is a personal team for each member.
     */
    public static boolean personalTeam(ForgeTeam team) {
        return team.universe.server.isSinglePlayer() && team.type == TeamType.SERVER
            && SINGLEPLAYER_TEAM_NAME.equals(team.getId());
    }

    public record OwnerDisplay(boolean team, String name) {
    }

    @SuppressWarnings("resource") // The ownership component retains its registration.
    public static @Nullable OwnerDisplay displayOwner(@Nullable MinecraftServer server, MachineInstance machine) {
        var bindings = machine.components().orderedBindings();
        for (int index = 0; index < bindings.size(); index++) {
            if (!(bindings.get(index).component() instanceof MachineOwnership ownership) || ownership.registration() == null)
                continue;
            var owner = ownership.identity().ownerId();
            if (Universe.loaded() && Universe.get().server == server) {
                var member = Universe.get().getPlayer(owner);
                if (member != null) {
                    var team = namedTeam(member);
                    return team == null ? new OwnerDisplay(false, member.getName())
                        : new OwnerDisplay(true, team.getTitle().getUnformattedText());
                }
            }
            var online = server == null ? null : server.getPlayerList().getPlayerByUUID(owner);
            if (online != null) return new OwnerDisplay(false, online.getName());
            var profile = server == null ? null : server.getPlayerProfileCache().getProfileByUUID(owner);
            return new OwnerDisplay(false, profile == null ? owner.toString() : profile.getName());
        }
        return null;
    }

    private static @Nullable ForgeTeam namedTeam(ForgePlayer member) {
        var team = member.team;
        return team != null && team.isValid() && team.type != TeamType.NONE && !personalTeam(team)
            && team.isMember(member) ? team : null;
    }

    public static String networkName(MinecraftServer server, NetworkRuntime.@Nullable TeamView view) {
        if (view == null || view.team() == null || view.teamId() == null) return "";
        var owner = view.ownerId();
        var teamId = view.teamId();
        if (!Universe.loaded() || Universe.get().server != server) return teamId;
        var member = Universe.get().getPlayer(owner);
        if (member == null) return teamId;
        var team = namedTeam(member);
        if (team != null && teamId.equals(team.getUIDCode())) return team.getTitle().getUnformattedText();
        return personalTeam(Universe.get(), member) ? member.getName() : teamId;
    }

    private static boolean personalTeam(Universe universe, ForgePlayer member) {
        if (!universe.server.isSinglePlayer()) return false;
        var team = member.team;
        return team == null || team.universe == universe && (team.type == TeamType.NONE || personalTeam(team) && team.isMember(member));
    }

    static String teamId(boolean personal, UUID member, String ftbId) {
        return personal ? member.toString() : ftbId;
    }

    /**
     * Resolves a personal ID only while its owner still belongs to the default FTB team.
     */
    public static @Nullable ForgePlayer personalOwner(Universe universe, String id) {
        final UUID owner;
        try {
            owner = UUID.fromString(id);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
        if (!owner.toString().equals(id)) return null;
        var player = universe.getPlayer(owner);
        return player != null && personalTeam(universe, player) ? player : null;
    }

    private static UUID requirePlayerId(@Nullable ForgePlayer player, String teamId, String role) {
        if (player == null || player.getId() == null) {
            throw new IllegalStateException("FTBLib team " + teamId + " contains an invalid " + role + " UUID");
        }
        return player.getId();
    }

    private static @Nullable OwnerTeamType mapType(TeamType type) {
        if (type == TeamType.PLAYER) {
            return OwnerTeamType.PLAYER;
        }
        if (type == TeamType.SERVER) {
            return OwnerTeamType.SERVER;
        }
        return null;
    }

    private static OwnerTeamResolution rejected(UUID ownerId, OwnerTeamResolutionStatus status, String message) {
        return OwnerTeamResolution.rejected(ownerId, status, message);
    }

    @Override
    public OwnerTeamResolution resolve(UUID ownerId) {
        if (!server.isCallingFromMinecraftThread()) {
            throw new IllegalStateException("FTBLib owner resolution requires the bound server thread");
        }
        if (!Universe.loaded()) {
            return rejected(ownerId, OwnerTeamResolutionStatus.UNIVERSE_UNAVAILABLE, "FTBLib universe is not loaded");
        }
        var universe = Universe.get();
        if (universe.server != server) {
            return rejected(ownerId, OwnerTeamResolutionStatus.UNIVERSE_UNAVAILABLE,
                "FTBLib universe belongs to another server session");
        }
        var owner = universe.getPlayer(ownerId);
        if (owner == null) {
            return rejected(ownerId, OwnerTeamResolutionStatus.OWNER_UNKNOWN, "FTBLib has no persistent owner " + ownerId);
        }
        if (personalTeam(universe, owner))
            return OwnerTeamResolution.resolved(ownerId, teamId(true, ownerId, ""), OwnerTeamType.PLAYER, ObjectSet.of(ownerId), ownerId);
        var team = owner.team;
        if (team == null) {
            return rejected(ownerId, OwnerTeamResolutionStatus.NO_TEAM, "Owner " + ownerId + " has no FTBLib team");
        }
        if (team.universe != universe) {
            throw new IllegalStateException("FTBLib owner team belongs to another universe");
        }
        if (!team.isValid()) {
            return rejected(ownerId, OwnerTeamResolutionStatus.INVALID_TEAM, "FTBLib owner team is invalid");
        }
        var type = mapType(team.type);
        if (type == null) {
            return rejected(ownerId, OwnerTeamResolutionStatus.UNSUPPORTED_TEAM_TYPE,
                "FTBLib team type " + team.type + " is not persistent machine ownership");
        }
        String teamId = teamId(false, ownerId, team.getUIDCode());
        var members = new ObjectOpenHashSet<UUID>();
        var elements = team.getMembers();
        for (int index = 0; index < elements.size(); index++) {
            var member = elements.get(index);
            members.add(requirePlayerId(member, teamId, "member"));
        }
        if (personalTeam(team) || !members.contains(ownerId)) {
            return rejected(ownerId, OwnerTeamResolutionStatus.INVALID_TEAM,
                "FTBLib team " + teamId + " does not contain queried owner " + ownerId);
        }
        var teamOwner = team.getOwner();
        var teamOwnerId = teamOwner == null ? null
            : requirePlayerId(teamOwner, teamId, "owner");
        return OwnerTeamResolution.resolved(ownerId, teamId, type, members, teamOwnerId);
    }
}
