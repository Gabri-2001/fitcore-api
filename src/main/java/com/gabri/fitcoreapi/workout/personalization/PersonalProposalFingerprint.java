package com.gabri.fitcoreapi.workout.personalization;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import java.security.MessageDigest;
import java.util.*;

/** Content identity, not authentication, persistence or a signature. */
final class PersonalProposalFingerprint {
    private final ObjectMapper json;
    // These are unordered collections in the input contract. All other arrays preserve order,
    // including priority ordering, exercise execution order and ranked candidate ordering.
    private static final Set<String> UNORDERED=Set.of("inventory","positions","excludedVariantCodes","requirements","cardioExcludedModalities");
    PersonalProposalFingerprint(ObjectMapper mapper){
        json=mapper.copy().setSerializationInclusion(JsonInclude.Include.ALWAYS);
    }
    String hash(Object value){
        try{
            var node=canonical(json.valueToTree(value),null);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(node)));
        }catch(Exception e){throw new IllegalStateException("Cannot fingerprint personal proposal",e);}
    }
    private JsonNode canonical(JsonNode n,String key){
        if(n.isObject()){
            ObjectNode out=json.createObjectNode();var fields=new TreeSet<String>();n.fieldNames().forEachRemaining(fields::add);
            for(String field:fields)out.set(field,canonical(n.get(field),field));return out;
        }
        if(n.isArray()){
            var values=new ArrayList<JsonNode>();n.forEach(v->values.add(canonical(v,null)));
            if(UNORDERED.contains(key==null?"":key))values.sort(Comparator.comparing(JsonNode::toString));
            ArrayNode out=json.createArrayNode();values.forEach(out::add);return out;
        }
        return n;
    }
}
