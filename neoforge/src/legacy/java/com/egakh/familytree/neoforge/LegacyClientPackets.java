package com.egakh.familytree.neoforge;

import com.egakh.familytree.client.FamilyTreeClient;
import com.egakh.familytree.network.payloads.*;

final class LegacyClientPackets {
    static void receive(SnapshotPagePayload packet) { FamilyTreeClient.receive(packet); }
    static void receive(RenamePetResult packet) { FamilyTreeClient.receive(packet); }
    static void receive(LinkParentsResult packet) { FamilyTreeClient.receive(packet); }
    static void receive(WaypointResult packet) { FamilyTreeClient.receive(packet); }
    static void receive(RelativesResult packet) { FamilyTreeClient.receive(packet); }
    static void receive(AppraisalResult packet) { FamilyTreeClient.receive(packet); }
    static void receive(BreedingRulesPayload packet) { FamilyTreeClient.receive(packet); }
    static void receive(FrameResult packet) { FamilyTreeClient.receive(packet); }
}
