package com.eqomply.rbisimplify.carveout;

import com.eqomply.rbisimplify.document.Dtos.CarveOutView;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.*;

/** Reads carve-outs for views ({@link CarveOuts} writes them). */
@Component
public class CarveOutViews {
    static final String CONFIRMED = CarveOuts.CONFIRMED;

    private final NamedParameterJdbcTemplate named;
    private final ObjectMapper json;

    public CarveOutViews(JdbcTemplate jdbc, ObjectMapper json) { this.named = new NamedParameterJdbcTemplate(jdbc); this.json = json; }

    /** The carve-out of each of these duties that an editor hasn't turned down, by code; all of them when codes is null. */
    public Map<String, CarveOutView> views(Collection<String> codes) {
        if (codes != null && codes.isEmpty()) return Map.of();
        Map<String, CarveOutView> out = new HashMap<>();
        String sql = "select obligation_code, address, names::text, kind, state from obligation_carve_out where state <> 'rejected'"
                + (codes == null ? "" : " and obligation_code in (:codes)");
        named.query(sql, new MapSqlParameterSource("codes", codes == null ? List.of("") : codes), rs -> {
            List<String> names = strings(rs.getString(3));
            String kind = rs.getString(4);
            boolean confirmed = CONFIRMED.equals(rs.getString(5));
            out.put(rs.getString(1), new CarveOutView(rs.getString(2), names, kind, confirmed, line(rs.getString(2), names, kind, confirmed)));
        });
        return out;
    }

    /** "Who it covers may be narrower: see para 5.1", "Covers only Upper Layer NBFCs, as para 5.1 says", "Doesn't cover HFCs, as para 5.1 says". */
    static String line(String address, List<String> names, String kind, boolean confirmed) {
        String where = address == null ? "RBI's text" : address.startsWith("Para ") ? "para " + address.substring(5) : address;
        if (!confirmed) return "Who it covers may be narrower: see " + where;
        String who = names.isEmpty() ? "the entities RBI names" : String.join(", ", names);
        return (CarveOutRules.Kind.EXCLUDES.value.equals(kind) ? "Doesn't cover " : "Covers only ") + who + ", as " + where + " says";
    }

    private List<String> strings(String jsonArray) {
        try {
            return jsonArray == null ? List.of() : List.of(json.readValue(jsonArray, String[].class));
        } catch (JsonProcessingException e) {
            return List.of();
        }
    }

}
