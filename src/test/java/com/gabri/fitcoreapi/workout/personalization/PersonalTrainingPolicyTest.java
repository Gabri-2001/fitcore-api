package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.ExperienceLevel;
import com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal;
import com.gabri.fitcoreapi.workout.service.WeeklyTrainingAnalysis;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.gabri.fitcoreapi.workout.personalization.PersonalTrainingPolicy.*;

class PersonalTrainingPolicyTest {
    @Test void allEvidenceAndRuleReferencesAreUniqueAndResolvable(){
        var sources=sources().stream().map(Source::id).toList();
        assertEquals(EnumSet.allOf(SourceId.class),EnumSet.copyOf(sources));
        assertEquals(sources.size(),new HashSet<>(sources).size());
        var ids=rules().stream().map(Rule::id).toList();
        assertEquals(EnumSet.allOf(RuleId.class),EnumSet.copyOf(ids));
        assertEquals(ids.size(),new HashSet<>(ids).size());
        for(var r:rules()){
            assertTrue(sources.containsAll(r.sources()));
            if(r.basis()==Basis.RESEARCH_SYNTHESIS)assertFalse(r.sources().isEmpty());
            assertFalse(r.boundary().isBlank());
        }
        for(var b:researchReferences()){
            assertTrue(sources.contains(b.source()));assertTrue(b.lower()>0);
            assertTrue(b.upper()==null||b.upper()>=b.lower());assertFalse(b.individualPrescription());
        }
    }
    @Test void everyFocusAndExperienceHasInternalPolicyButNoPrescription(){
        for(var f:ProgramGoal.values())for(var e:ExperienceLevel.values()){
            var p=forProfile(f,e);
            assertEquals(f,p.focus().focus());assertEquals(e,p.experience());
            assertEquals(ReviewStatus.INTERNAL_REVIEW_REQUIRED,p.reviewStatus());
            assertFalse(p.numericalDoseDefined());assertFalse(p.canGenerate());assertFalse(p.canSave());
            assertEquals(WeeklyTrainingAnalysis.POLICY_VERSION,p.doseAccountingVersion());
            assertEquals(WeeklyTrainingAnalysis.SECONDARY_WEIGHT,p.indirectSeriesWeight());
            assertTrue(p.focus().rules().contains(RuleId.HARD_CONSTRAINTS_BEFORE_PREFERENCES));
            assertEquals(p.focus().rules().size(),p.applicableRules().size());
            assertEquals(p,forProfile(f,e));
        }
    }
    @Test void mobilityDoesNotInheritRirAndAerobicDoseIsSeparate(){
        var m=forProfile(ProgramGoal.MOBILITY,ExperienceLevel.BEGINNER);
        assertTrue(m.focus().mobilityMain());assertFalse(m.focus().resistanceMain());
        assertFalse(m.focus().rules().contains(RuleId.RIR_UNCERTAINTY));
        var aerobic=forProfile(ProgramGoal.AEROBIC_ENDURANCE,ExperienceLevel.ADVANCED);
        assertTrue(aerobic.focus().cardioMain());assertFalse(aerobic.focus().resistanceMain());
        assertTrue(aerobic.focus().rules().contains(RuleId.CARDIO_SEPARATE_DOSE));
        var hybrid=forProfile(ProgramGoal.GENERAL_FITNESS,ExperienceLevel.INTERMEDIATE);
        assertTrue(hybrid.focus().resistanceMain());assertTrue(hybrid.focus().cardioMain());
    }
    @Test void experienceDoesNotInventRecoveryOrNumericalVolume(){
        var beginner=forProfile(ProgramGoal.HYPERTROPHY,ExperienceLevel.BEGINNER);
        var advanced=forProfile(ProgramGoal.HYPERTROPHY,ExperienceLevel.ADVANCED);
        assertEquals(beginner.applicableRules(),advanced.applicableRules());
        assertTrue(advanced.focus().rules().contains(RuleId.EXPERIENCE_NOT_RECOVERY_CAPACITY));
        assertTrue(advanced.focus().rules().contains(RuleId.NO_MANDATORY_FAILURE));
        assertThrows(UnsupportedOperationException.class,()->advanced.applicableRules().clear());
        assertThrows(UnsupportedOperationException.class,()->sources().clear());
    }
}
