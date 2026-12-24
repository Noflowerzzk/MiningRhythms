import { readFileSync, writeFileSync, mkdirSync, mkdtempSync, rmSync, existsSync } from "node:fs";
import { resolve, join, posix } from "node:path";
import { tmpdir } from "node:os";
import { spawnSync } from "node:child_process";
import { createHash } from "node:crypto";
import { unzipSync, zipSync, strToU8, strFromU8 } from "fflate";
import { convertOsu, OSU_CONVERTER_VERSION } from "../shared/osu.js";
import { manifestSchema } from "../shared/schema.js";
import { readPackage, Store } from "../server/store.js";

const args=process.argv.slice(2),input=args[0];
const option=(key:string)=>{const i=args.indexOf(key);return i<0?undefined:args[i+1];};
if(!input||args.includes("--help")){
  console.log('npm run convert:osu -- <file.osz> --license "授权说明" [--difficulty "难度.osu"] [--out artifacts/converted] [--publish]');
  process.exit(0);
}
const license=option("--license");if(!license)throw Error("请用 --license 记录音频与谱面的授权信息；个人使用可填 private-use，不能公开发布");
if(args.includes("--publish")&&license==="private-use")throw Error("private-use 包不能发布");
const bytes=readFileSync(resolve(input));if(bytes.length>128*1024*1024)throw Error("osz 超过 128 MiB");
let count=0,total=0;
const safe=(name:string)=>{const p=name.replaceAll("\\","/");if(p.startsWith("/")||p.includes(":")||p.split("/").some(s=>s===".."||s==="."))throw Error("不安全的 osz 路径");return p;};
const extracted=unzipSync(bytes,{filter:file=>{
  safe(file.name);if(++count>4096||(total+=file.originalSize)>256*1024*1024)throw Error("osz 解压超限");
  return /\.(osu|mp3|ogg|wav)$/i.test(file.name);
}});
const files=Object.fromEntries(Object.entries(extracted).map(([name,data])=>[safe(name),data]));
const names=Object.keys(files).filter(n=>n.endsWith(".osu")&&(!option("--difficulty")||n===option("--difficulty"))&&(!option("--beatmap-id")||strFromU8(files[n]).match(/^BeatmapID\s*:\s*(\d+)\s*$/m)?.[1]===option("--beatmap-id")));
if(!names.length)throw Error("找不到指定 .osu 难度");
const directory=resolve(option("--out")??"artifacts/converted");mkdirSync(directory,{recursive:true});
const temp=mkdtempSync(join(tmpdir(),"miningrhythms-osu-"));
const store=args.includes("--publish")?new Store():undefined;
try {
  for(const name of names){
    const result=convertOsu(strFromU8(files[name]));
    const audioName=safe(posix.join(posix.dirname(name),safe(result.audioFilename)));
    const audio=files[audioName];if(!audio)throw Error(`缺少音频 ${audioName}`);
    const digest=createHash("sha256").update(files[name]).update(audio).update(license).update(OSU_CONVERTER_VERSION).digest("hex");
    const id=`osu-${digest.slice(0,24)}`;
    const source=join(temp,"source.audio"),target=join(temp,"audio.ogg");writeFileSync(source,audio);
    const ffmpeg=spawnSync("ffmpeg",["-y","-v","error","-i",source,"-vn","-af",`adelay=${result.padding}:all=1,apad`,"-t",String(result.chart.duration/1000),"-c:a","libvorbis","-q:a","5",target],{encoding:"utf8",timeout:120000,windowsHide:true});
    if(ffmpeg.error||ffmpeg.status!==0)throw Error(`音频转换失败：${ffmpeg.error?.message??ffmpeg.stderr}`);
    const m=result.metadata;
    const manifest=manifestSchema.parse({schemaVersion:1,id,version:1,title:m.TitleUnicode||m.Title||"Untitled",artist:m.ArtistUnicode||m.Artist||"Unknown",author:m.Creator||"Unknown",difficulty:m.Version||"Converted",bpm:result.bpm,audio:"audio.ogg",chart:"chart.json",license,source:{kind:"osu",originalId:m.BeatmapID||digest,converterVersion:OSU_CONVERTER_VERSION}});
    const output=join(directory,id+".mrmap");
    // Published ZIP bytes are immutable; reuse an existing conversion only after validation.
    let packed:Uint8Array;
    if(existsSync(output)){packed=readFileSync(output);const old=readPackage(packed);if(JSON.stringify(old.manifest)!==JSON.stringify(manifest)||JSON.stringify(old.chart)!==JSON.stringify(result.chart))throw Error("已有转换包内容不匹配");}
    else {packed=zipSync({"manifest.json":strToU8(JSON.stringify(manifest)),"chart.json":strToU8(JSON.stringify(result.chart)),"audio.ogg":readFileSync(target)});readPackage(packed);writeFileSync(output,packed,{flag:"wx"});}
    const report={inputFile:name,outputFile:output,paddingMs:result.padding,...result.report,published:!!store,ranked:false};
    if(store)store.publish(packed,false);
    writeFileSync(join(directory,id+".report.json"),JSON.stringify(report,null,2));console.log(JSON.stringify(report));
  }
} finally {store?.close();rmSync(temp,{recursive:true,force:true});}
