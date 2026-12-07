package com.gabri.fitcoreapi.workout.personalization;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class PersonalProposalFingerprintTest {
    private final PersonalProposalFingerprint hash=new PersonalProposalFingerprint(new ObjectMapper());
    @Test void objectAndUnorderedCollectionOrderDoNotChangeIdentity(){
        var a=new LinkedHashMap<String,Object>();a.put("inventory",List.of("WALL","FLOOR_SPACE"));a.put("priorities",List.of("BACK","GLUTES"));
        var b=new LinkedHashMap<String,Object>();b.put("priorities",List.of("BACK","GLUTES"));b.put("inventory",List.of("FLOOR_SPACE","WALL"));
        assertEquals(hash.hash(a),hash.hash(b));assertTrue(hash.hash(a).matches("[0-9a-f]{64}"));
        b.put("priorities",List.of("GLUTES","BACK"));assertNotEquals(hash.hash(a),hash.hash(b));
    }
    @Test void unknownAndExplicitEmptyAndChangedValuesRemainDistinct(){
        var a=new HashMap<String,Object>();a.put("cardioExcludedModalities",null);a.put("goalVersion",1);
        var b=new HashMap<>(a);b.put("cardioExcludedModalities",List.of());
        assertNotEquals(hash.hash(a),hash.hash(b));b.put("goalVersion",2);
        assertNotEquals(hash.hash(a),hash.hash(b));
    }
    @Test void executionOrderAndSetCountArePartOfIdentity(){
        var a=Map.of("exercises",List.of(Map.of("code","a","sets",1),Map.of("code","b","sets",2)));
        var b=Map.of("exercises",List.of(Map.of("code","b","sets",2),Map.of("code","a","sets",1)));
        assertNotEquals(hash.hash(a),hash.hash(b));
        assertNotEquals(hash.hash(a),hash.hash(Map.of("exercises",List.of(Map.of("code","a","sets",2),Map.of("code","b","sets",2)))));
    }
    @Test void policyManifestIsCompleteAndImmutable(){
        var policies=PersonalProposalModel.policies();
        assertEquals(18,policies.size());
        assertEquals(PersonalTimeFitPolicy.VERSION,policies.get("timeFit"));
        assertEquals(PersonalExerciseSelection.POLICY_VERSION,policies.get("candidates"));
        assertThrows(UnsupportedOperationException.class,()->policies.clear());
    }
}
