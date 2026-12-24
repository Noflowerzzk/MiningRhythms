import type { Chart, Replay } from "../shared/schema.js";
import { sliderPosition } from "../shared/judge.js";

export const sliderChart:Chart={schemaVersion:5,ruleset:"mining-v1",duration:4500,
  notes:[{id:"slider",type:"slider",time:1500,endTime:3500,x:-3,y:0,z:6,approach:1200,
    path:{points:[{x:-3,z:6},{x:0,z:4},{x:3,z:6}],spans:2,spanDuration:1000}}]};
export function sliderReplay(mode="follow",chart=sliderChart):Replay{
  const n=chart.notes[0];
  return {schemaVersion:5,ruleset:"mining-v1",endTime:chart.duration,paused:false,assisted:false,offset:0,
    frames:Array.from({length:Math.floor(chart.duration/25)+1},(_,i)=>{
      const t=i*25,ox=Math.sin(t/900)*.4,oy=1.62,oz=.2;
      const target=mode==="stationary"?{x:n.x,z:n.z}:sliderPosition(n,t);
      const x=target.x-ox,y=.5-oy,z=target.z-oz,d=Math.hypot(x,y,z);
      const down=mode!=="no-head"&&t>=n.time&&t<=n.endTime!&&!(mode==="release"&&t>1900&&t<3000);
      return {t,x:x/d,y:y/d,z:z/d,down,ox,oy,oz};
    })};
}
