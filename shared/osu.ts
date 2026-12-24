import { chartSchema, validateChart, type Chart } from "./schema.js";

import { osuSliderPath } from "./slider-path.js";
export const OSU_CONVERTER_VERSION = "2.0.0";
export interface OsuConversion {
  chart: Chart;
  audioFilename: string;
  metadata: Record<string,string>;
  bpm: number;
  padding: number;
  report: { input: number; output: number; skipped: number; shortened: number; shortSliders: number; spinners: number };
}

/** Standard osu circles -> taps; sliders -> moving path targets with repeats. */
export function convertOsu(text: string): OsuConversion {
  if(!text.replace(/^\uFEFF/,"").startsWith("osu file format v"))throw Error("不是 osu 谱面");
  const sections:Record<string,string[]>={};let section="";
  for(const raw of text.split(/\r?\n/)) {
    const line=raw.trim();if(!line||line.startsWith("//"))continue;
    if(/^\[.+\]$/.test(line)){section=line.slice(1,-1);sections[section]??=[];}
    else (sections[section]??=[]).push(line);
  }
  const properties=(name:string)=>Object.fromEntries((sections[name]??[]).map(line=>{const i=line.indexOf(":");return [line.slice(0,i).trim(),line.slice(i+1).trim()];}));
  const general=properties("General"),metadata=properties("Metadata"),difficulty=properties("Difficulty");
  if(Number(general.Mode??0)!==0)throw Error("目前仅支持 osu!standard");
  if(!general.AudioFilename)throw Error("缺少 AudioFilename");
  const numeric=(value:string|undefined,label:string)=>{if(value===undefined||value.trim()===""||!Number.isFinite(Number(value)))throw Error(`无效 ${label}`);return Number(value);};
  const multiplier=numeric(difficulty.SliderMultiplier??"1.4","SliderMultiplier");
  if(multiplier<=0||multiplier>20)throw Error("无效滑条倍率");
  const timing=(sections.TimingPoints??[]).map(line=>{
    const f=line.split(",");return {time:numeric(f[0],"timing time"),beat:numeric(f[1],"beat length"),red:f[6]!=="0"};
  }).sort((a,b)=>a.time-b.time);
  if(!timing.some(p=>p.red&&p.beat>0))throw Error("缺少有效节拍点");
  for(const p of timing)if(p.red?p.beat<=0:p.beat>=0)throw Error("无效节拍点");
  const ar=Math.max(0,Math.min(10,numeric(difficulty.ApproachRate??difficulty.OverallDifficulty??"5","AR")));
  const approach=Math.round(ar<5?1800-120*ar:1200-150*(ar-5));
  const objects=(sections.HitObjects??[]).map((line,index)=>{
    const f=line.split(","),x=numeric(f[0],"x"),y=numeric(f[1],"y"),time=numeric(f[2],"time"),type=numeric(f[3],"type");
    if(time<0||time>600000||!Number.isInteger(type)||x<0||x>512||y<0||y>384)throw Error("音符超出支持范围");
    let end=time;
    if(type&2){
      let beat=timing.find(p=>p.red)!.beat,sv=1;
      for(const p of timing){if(p.time>time)break;if(p.red){beat=p.beat;sv=1;}else sv=Math.max(.1,Math.min(10,-100/p.beat));}
      const spans=numeric(f[6],"slider spans"),length=numeric(f[7],"slider length");
      if(!Number.isInteger(spans)||spans<1||spans>10000||length<=0)throw Error("无效滑条");
      end=time+length/(100*multiplier*sv)*beat*spans;
    }else if(type&8){end=numeric(f[5],"spinner end");if(end<=time)throw Error("无效转盘");}
    else if(!(type&1))throw Error("不支持的音符类型");
    if(end>600000)throw Error("谱面超过十分钟");
    return {x,y,time:Math.round(time),end:Math.round(end),type,index,curve:f[5],spans:Number(f[6]),length:Number(f[7])};
  }).sort((a,b)=>a.time-b.time||a.index-b.index);
  if(!objects.length||objects.length>10000)throw Error("音符数量无效");
  const padding=Math.max(0,1500-objects[0].time);
  const report={input:objects.length,output:0,skipped:0,shortened:0,shortSliders:0,spinners:0};
  const notes:Chart["notes"]=[];
  for(let i=0;i<objects.length;i++){
    const o=objects[i],time=o.time+padding,previous=notes.at(-1);
    // Keep original beat timestamps. Thin unplayable streams instead of shifting music rhythm.
    if(previous&&time<(previous.endTime??previous.time)+160){report.skipped++;continue;}
    let end=o.end+padding;
    let next:typeof o|undefined;
    for(let j=i+1;j<objects.length;j++)if(objects[j].time>=o.time+160){next=objects[j];break;}
    if(next&&end>next.time+padding-160){end=next.time+padding-160;report.shortened++;}
    const hold=end-time>=200,slider=hold&&(o.type&2)!==0;
    if((o.type&2)&&!hold)report.shortSliders++;
    if(o.type&8)report.spinners++;
    // Preserve left/right and depth; a compact forward field remains playable while walking.
    notes.push({id:`osu-${o.index}`,type:slider?"slider":hold?"hold":"tap",time,...(hold?{endTime:end}:{}),x:Number(((o.x-256)/256*5.6).toFixed(3)),y:0,z:Number((3.2+(384-o.y)/384*4.8).toFixed(3)),approach,...(slider?{path:osuSliderPath(o.x,o.y,o.curve,o.length,o.spans,(o.end-o.time)/o.spans)}:{})});
  }
  const duration=Math.max(2000,...notes.map(n=>(n.endTime??n.time)+1000));
  const chart=chartSchema.parse({schemaVersion:5,ruleset:"mining-v1",duration,notes});validateChart(chart);
  report.output=notes.length;
  return {chart,audioFilename:general.AudioFilename,metadata,bpm:Math.min(500,60000/timing.find(p=>p.red)!.beat),padding,report};
}
