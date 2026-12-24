import { readFileSync, writeFileSync, mkdirSync } from "node:fs";
import { unzipSync, zipSync, strToU8 } from "fflate";
// Original music and original demonstration chart; no third-party beatmap is redistributed.
const audio=unzipSync(readFileSync("artifacts/maps/first-light.mrmap"))["audio.ogg"];
const source=`osu file format v14
[General]
AudioFilename: original.ogg
Mode:0
[Metadata]
Title:First Light - osu conversion demo
TitleUnicode:初光 · osu 转换示例
Artist:MiningRhythms
Creator:MiningRhythms
Version:Walk & Hold
[Difficulty]
SliderMultiplier:1.4
ApproachRate:4
[TimingPoints]
0,600,4,2,0,100,1,0
6000,-50,4,2,0,100,0,0
[HitObjects]
128,192,1500,1,0
384,192,2700,1,0
256,120,3900,2,0,B|300:150|320:200,2,140
128,260,5700,1,0
384,220,6900,2,0,L|256:220,2,280
256,192,8700,8,0,9900
128,192,10500,1,0
384,192,11700,1,0
`;
mkdirSync("artifacts/osu",{recursive:true});
writeFileSync("artifacts/osu/original-demo.osz",zipSync({"demo.osu":strToU8(source),"original.ogg":audio}));
console.log("artifacts/osu/original-demo.osz (CC0-1.0)");
