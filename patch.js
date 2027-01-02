const fs = require("fs");
const crypto = require("crypto");
const dir = "app/src/main/java/com/example/ui/screens/";
const files = [
["AgentWorkspaceScreen.kt","a223206f938dbb15382268563cf25e582b77bd81",[
[1342,1350,["    // Follows the run (open while working, closed after) until the user taps.","    var choice by remember(entries.firstOrNull()?.id, defaultExpanded) { mutableStateOf<Boolean?>(null) }","    val expanded = choice ?: (running || defaultExpanded)"]],
[1369,1370,["                    text = when {","                        running -> liveSummary.orEmpty()","                        failed > 0 -> \"${usedToolsLabel(entries.size)} · $failed failed\"","                        else -> usedToolsLabel(entries.size)","                    },"]],
[1408,1412,["    val summary = entry.toolArgsJson.orEmpty().trim()","    // The file, command or pattern the call acted on, shown on the collapsed row.","    val target = remember(summary) {","        Regex(\"\"\"\"(?:path|file_path|filePath|command|pattern)\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"\"\"\")","            .find(summary)?.groupValues?.get(1)?.replace(\"\\\\\\\"\", \"\\\"\")"]],
[1413,1422,[]],
[1427,1428,["                .semantics {","                    stateDescription = (if (!entry.isCompleted) \"Running, \" else if (entry.isError) \"Failed, \" else \"Completed, \") +","                        if (expanded) \"Expanded\" else \"Collapsed\"","                }"]],
[1435,1436,["                AirSpinner(Modifier.size(8.dp), ext.accentBlue)"]],
[1437,1442,["                Box(","                    Modifier","                        .size(8.dp)","                        .clip(RoundedCornerShape(50))","                        .background(if (entry.isError) ext.statusDanger else ext.statusSuccess)"]],
[1444,1445,["            Spacer(Modifier.width(10.dp))"]],
[1446,1447,["                text = if (target == null) toolLabel else \"$toolLabel  $target\","]],
[1448,1448,["                fontFamily = CodeFontFamily,"]],
[1453,1463,["            if (entry.isError) {","                Spacer(Modifier.width(8.dp))","                AirText(\"Failed\", style = AgentWorkspaceTypography.labelSmall, color = ext.statusDanger)","            }"]]
]],
["MarketplaceProfileView.kt","12fc7c546b1e22948a525216fabcb3f6361ba95f",[
[26,28,[]],
[287,288,[]],
[301,301,["    val meta = metadataItems.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(\" · \")"]],
[304,307,["            .padding(horizontal = 20.dp)","            .padding(top = 8.dp, bottom = 16.dp),","        verticalArrangement = Arrangement.spacedBy(14.dp)"]],
[308,339,["        Row(","            verticalAlignment = Alignment.CenterVertically,","            horizontalArrangement = Arrangement.spacedBy(14.dp)","        ) {","            MarketplaceAvatar(title = title, iconUrl = iconUrl, isSkill = isSkill, size = 56.dp, cornerRadius = 14.dp)","            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {"]],
[340,344,["                    text = title,","                    style = AirCodeType.title.copy(fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold),","                    color = colors.textPrimary,","                    maxLines = 2,"]],
[346,365,["                if (publisher.isNotBlank()) {","                    AirText(","                        text = publisher,","                        style = AirCodeType.secondary,","                        color = if (onPublisherClick != null) colors.accentBlue else colors.textSecondary,","                        maxLines = 1,","                        overflow = TextOverflow.Ellipsis,","                        modifier = if (onPublisherClick != null) {","                            Modifier.clickable(role = Role.Button, onClick = onPublisherClick).padding(vertical = 4.dp)","                        } else Modifier"]],
[367,378,["                if (!statusLabel.isNullOrBlank()) {","                    AirText(statusLabel, style = AirCodeType.secondary, color = statusColor ?: colors.textPrimary)","                }","                if (meta.isNotEmpty()) {","                    AirText(meta, style = AirCodeType.secondary, color = colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)"]],
[382,384,["            Box(Modifier.fillMaxWidth(), propagateMinConstraints = true) { primaryAction() }"]],
[495,509,["                AirText(","                    link.label,","                    style = AirCodeType.rowTitle.copy(fontSize = 14.5.sp, fontWeight = FontWeight.Medium),","                    color = colors.textPrimary,","                    modifier = Modifier.weight(1f)","                )"]],
[651,655,[]],
[713,714,[]],
[717,737,["        ProfileSectionHeading(\"SKILL.md\")"]],
[738,761,["        val lines = remember(bodyWithoutFrontmatter) { bodyWithoutFrontmatter.lines() }","        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {","            var inCodeFence = false","            val fenceBuffer = StringBuilder()"]],
[762,773,["            lines.forEach { rawLine ->","                if (rawLine.trimStart().startsWith(\"```\")) {","                    if (inCodeFence) {","                        val snippet = fenceBuffer.toString().trimEnd()","                        fenceBuffer.clear()","                        inCodeFence = false","                        if (snippet.isNotEmpty()) {","                            ProfileCodeFence(snippet)"]],
[774,776,[]],
[777,783,["                        inCodeFence = true","                    }","                } else if (inCodeFence) {","                    fenceBuffer.append(rawLine).append('\\n')","                } else {","                    val trimmed = rawLine.trimEnd()","                    when {","                        trimmed.isBlank() -> Spacer(Modifier.height(4.dp))","                        trimmed.startsWith(\"### \") -> AirText(","                            trimmed.removePrefix(\"### \"),","                            style = AirCodeType.rowTitle.copy(fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold),","                            color = colors.textPrimary,","                            modifier = Modifier.padding(top = 6.dp)","                        )","                        trimmed.startsWith(\"## \") -> AirText(","                            trimmed.removePrefix(\"## \"),","                            style = AirCodeType.rowTitle.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),","                            color = colors.textPrimary,","                            modifier = Modifier.padding(top = 10.dp)","                        )","                        trimmed.startsWith(\"# \") -> AirText(","                            trimmed.removePrefix(\"# \"),","                            style = AirCodeType.title.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),","                            color = colors.textPrimary,","                            modifier = Modifier.padding(top = 8.dp)","                        )","                        trimmed.startsWith(\"- \") || trimmed.startsWith(\"* \") -> Row(","                            horizontalArrangement = Arrangement.spacedBy(8.dp)","                        ) {","                            AirText(\"•\", style = AirCodeType.body, color = colors.textSecondary)","                            AirText(","                                trimmed.drop(2),","                                style = AirCodeType.body.copy(lineHeight = 22.sp),"]],
[784,813,["                                modifier = Modifier.weight(1f)"]],
[815,815,["                        else -> AirText(","                            trimmed,","                            style = AirCodeType.body.copy(lineHeight = 22.sp),","                            color = colors.textSecondary","                        )"]],
[817,817,["            }"]],
[818,821,["            if (inCodeFence && fenceBuffer.isNotEmpty()) {","                ProfileCodeFence(fenceBuffer.toString().trimEnd())"]]
]]
];
const out = files.map(([name, sha, ops]) => {
  const lines = fs.readFileSync(dir + name, "utf8").split("\n");
  for (const [start, end, add] of ops.reverse()) lines.splice(start, end - start, ...add);
  const text = lines.join("\n");
  const got = crypto.createHash("sha1").update(`blob ${Buffer.byteLength(text)}\0`).update(text).digest("hex");
  if (got !== sha) throw new Error(`${name}: result does not match the tested version`);
  return [dir + name, text];
});
for (const [path, text] of out) fs.writeFileSync(path, text);
