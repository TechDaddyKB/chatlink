// ChatLink ingest: reads one message from the ChatLink mod and stores it in Cuebot globals.
//   stats        -> ~mc_<key>~ for every stat (persisted), e.g. ~mc_deaths~, ~mc_days_since_death~
//   hello        -> ~mc_connected~ ~mc_in_world~ ~mc_world~ ~mc_hardcore~ ~mc_mod_version~
//   capabilities -> ~mc_cap_<key>~, e.g. ~mc_cap_paused~, ~mc_cap_fx_tnt~
//   event        -> ~mc_last_event~, and %mcEvent% plus %mc_<field>% for later steps
//   result       -> ~mc_last_result~; refused channel-point effects are refunded (Cancel)
//   stat         -> ~mc_stat_<key>~ and %mcStatKey% %mcStatValue% %mcReqId%
var raw = Args.TryGetValue("message", out var m) ? m?.ToString() ?? "" : "";
System.Text.Json.JsonDocument doc;
try { doc = System.Text.Json.JsonDocument.Parse(raw); }
catch { await Cb.Log("ChatLink: message was not JSON: " + raw, "Warning"); return false; }
var root = doc.RootElement;
if (root.ValueKind != System.Text.Json.JsonValueKind.Object) return false;

Func<System.Text.Json.JsonElement, object> val = v =>
{
    switch (v.ValueKind)
    {
        case System.Text.Json.JsonValueKind.Number: return v.TryGetInt64(out var l) ? (object)l : v.GetDouble();
        case System.Text.Json.JsonValueKind.True: return true;
        case System.Text.Json.JsonValueKind.False: return false;
        case System.Text.Json.JsonValueKind.String: return v.GetString() ?? "";
        default: return v.ToString();
    }
};
// Note: a JSON true/false comes back as "True"/"False" here (.NET), so compare lower-cased.
Func<string, string> str = k => root.TryGetProperty(k, out var v) ? (v.ValueKind == System.Text.Json.JsonValueKind.String ? v.GetString() ?? "" : v.ToString()) : "";
// Numbers and true/false go through the "Set global variable" step with autoType, so they are stored as real
// numbers (overlay counters, greater-than checks). Text goes through globals.set, which never re-reads
// %variables% inside viewer-supplied text.
Func<string, object, bool, Task> set = async (name, value, persisted) =>
{
    string typed = value switch
    {
        bool b => b ? "true" : "false",
        long l => l.ToString(System.Globalization.CultureInfo.InvariantCulture),
        double d => d.ToString(System.Globalization.CultureInfo.InvariantCulture),
        _ => null
    };
    if (typed != null)
        await Cb.Step("core.setGlobal", new Dictionary<string, string> { ["name"] = name, ["mode"] = "Value", ["value"] = typed, ["persisted"] = persisted ? "true" : "false", ["autoType"] = "true" });
    else
        await Cb.Call("globals.set", new { name, value = value?.ToString() ?? "", persisted });
};

var type = str("type");
Args["mcType"] = type;
Args["mcEvent"] = "";
var skip = new HashSet<string> { "type", "v", "scope", "reason" };

switch (type)
{
    case "stats":
        foreach (var p in root.EnumerateObject())
            if (!skip.Contains(p.Name)) await set("mc_" + p.Name, val(p.Value), true);
        await set("mc_last_update", DateTime.Now.ToString("HH:mm:ss"), false);
        break;

    case "hello":
        await set("mc_connected", true, false);
        await set("mc_in_world", str("in_world").ToLowerInvariant() == "true", false);
        await set("mc_world", str("world"), true);
        await set("mc_hardcore", str("hardcore").ToLowerInvariant() == "true", true);
        await set("mc_mod_version", str("mod_version"), true);
        await set("mc_revive_mode", str("revive_mode"), true);
        break;

    case "capabilities":
        foreach (var p in root.EnumerateObject())
            if (p.Name != "type" && p.Name != "v") await set("mc_cap_" + p.Name, val(p.Value), false);
        break;

    case "event":
    {
        var ev = str("event");
        Args["mcEvent"] = ev;
        foreach (var p in root.EnumerateObject()) Args["mc_" + p.Name] = val(p.Value);
        await set("mc_last_event", ev, false);
        if (ev == "world_closed") await set("mc_in_world", false, false);
        if (ev == "paused" || ev == "resumed") await set("mc_cap_paused", ev == "paused", false);
        if (ev == "death") await set("mc_last_death_message", str("cause"), true);
        if (ev == "advancement") await set("mc_last_adv", str("name"), true);
        await Cb.Log("ChatLink event: " + raw, "Info");
        break;
    }

    case "result":
    {
        foreach (var p in root.EnumerateObject()) Args["mc_" + p.Name] = val(p.Value);
        var status = str("status");
        var line = $"{status} {str("effect")} for {str("viewer")}" + (str("reason") != "" ? $" ({str("reason")})" : "") + (str("detail") != "" ? $": {str("detail")}" : "");
        await set("mc_last_result", line, false);
        if (status == "refused" && str("refundable").ToLowerInvariant() == "true" && str("rewardId") != "" && str("redemptionId") != "")
        {
            await Cb.Call("twitch.updateRedemption", new { rewardId = str("rewardId"), redemptionId = str("redemptionId"), status = "Cancel" });
            await Cb.Log("ChatLink: refunded " + line, "Info");
        }
        else if (status == "done" && str("refundable").ToLowerInvariant() == "true" && str("rewardId") != "" && str("redemptionId") != "")
        {
            await Cb.Call("twitch.updateRedemption", new { rewardId = str("rewardId"), redemptionId = str("redemptionId"), status = "Fulfil" });
        }
        break;
    }

    case "stat":
        await set("mc_stat_" + str("key"), root.TryGetProperty("value", out var sv) ? val(sv) : "", false);
        Args["mcStatKey"] = str("key");
        Args["mcStatValue"] = str("value");
        Args["mcReqId"] = str("reqId");
        break;

    case "pong":
        await set("mc_last_pong", DateTime.Now.ToString("HH:mm:ss"), false);
        break;
}
return true;
