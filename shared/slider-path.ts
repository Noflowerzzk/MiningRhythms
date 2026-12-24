import type { Note } from "./schema.js";
type Point={x:number;z:number};
const lerp=(a:Point,b:Point,t:number):Point=>({x:a.x+(b.x-a.x)*t,z:a.z+(b.z-a.z)*t});
const distance=(a:Point,b:Point)=>Math.hypot(a.x-b.x,a.z-b.z);
const clamp=(n:number,a:number,b:number)=>Math.max(a,Math.min(b,n));

/** Same bounded piecewise curves as the Java client converter. */
export function osuSliderPath(x:number,y:number,curve:string,length:number,spans:number,spanDuration:number):NonNullable<Note["path"]>{
  const fields=curve.split("|");
  if(fields.length<2||fields.length>257||!["L","B","P","C"].includes(fields[0])||!Number.isFinite(length)||length<=0||length>20000)throw Error("滑条路径无效");
  const controls:Point[]=[{x,z:y}];
  for(const field of fields.slice(1)){const xy=field.split(":").map(Number);if(xy.length!==2||!xy.every(Number.isFinite)||xy.some(v=>Math.abs(v)>2048))throw Error("滑条控制点无效");controls.push({x:xy[0],z:xy[1]});}
  const poly:Point[]=[];
  function append(p:Point){if(!poly.length||distance(poly.at(-1)!,p)>1e-7)poly.push(p);if(poly.length>16384)throw Error("滑条曲线过于复杂");}
  function bezier(p:Point[],depth=0){
    if(p.length<2){p.forEach(append);return;}
    let polygon=0;for(let i=1;i<p.length;i++)polygon+=distance(p[i-1],p[i]);
    if(depth>=12||polygon-distance(p[0],p.at(-1)!)<.05){append(p[0]);append(p.at(-1)!);return;}
    const work=p.slice(),left=[work[0]],right=[work.at(-1)!];
    for(let size=p.length-1;size>0;size--){for(let i=0;i<size;i++)work[i]=lerp(work[i],work[i+1],.5);left.push(work[0]);right.push(work[size-1]);}
    bezier(left,depth+1);bezier(right.reverse(),depth+1);
  }
  function beziers(){let first=0;for(let i=1;i<controls.length;i++)if(i===controls.length-1||distance(controls[i],controls[i+1])===0){bezier(controls.slice(first,i+1));first=i+1;}}
  function arc(){
    if(controls.length!==3)return false;
    const [a,b,c]=controls,det=2*(a.x*(b.z-c.z)+b.x*(c.z-a.z)+c.x*(a.z-b.z));if(Math.abs(det)<1e-6)return false;
    const aa=a.x*a.x+a.z*a.z,bb=b.x*b.x+b.z*b.z,cc=c.x*c.x+c.z*c.z;
    const cx=(aa*(b.z-c.z)+bb*(c.z-a.z)+cc*(a.z-b.z))/det,cy=(aa*(c.x-b.x)+bb*(a.x-c.x)+cc*(b.x-a.x))/det;
    const angle=(v:number)=>(v%(2*Math.PI)+2*Math.PI)%(2*Math.PI);
    const start=Math.atan2(a.z-cy,a.x-cx),mid=angle(Math.atan2(b.z-cy,b.x-cx)-start),end=angle(Math.atan2(c.z-cy,c.x-cx)-start),sweep=mid<=end?end:end-2*Math.PI,radius=Math.hypot(a.x-cx,a.z-cy),count=clamp(Math.ceil(Math.abs(sweep)*radius/3),8,2048);
    for(let i=0;i<=count;i++){const a=start+sweep*i/count;append({x:cx+radius*Math.cos(a),z:cy+radius*Math.sin(a)});}return true;
  }
  if(fields[0]==="L")controls.forEach(append);
  else if(fields[0]==="P"){if(!arc())beziers();}
  else if(fields[0]==="C"){
    const cat=(a:number,b:number,c:number,d:number,t:number)=>.5*(2*b+(-a+c)*t+(2*a-5*b+4*c-d)*t*t+(-a+3*b-3*c+d)*t*t*t);
    for(let i=0;i<controls.length-1;i++){const a=controls[Math.max(0,i-1)],b=controls[i],c=controls[i+1],d=controls[Math.min(controls.length-1,i+2)];for(let step=0;step<=50;step++){const t=step/50;append({x:cat(a.x,b.x,c.x,d.x,t),z:cat(a.z,b.z,c.z,d.z,t)});}}
  }else beziers();
  if(poly.length<2)throw Error("滑条路径长度为零");
  const cumulative=[0];for(let i=1;i<poly.length;i++)cumulative.push(cumulative[i-1]+distance(poly[i-1],poly[i]));
  const actual=cumulative.at(-1)!,count=clamp(Math.ceil(length/8)+1,2,128),points:Point[]=[];let segment=1;
  for(let i=0;i<count;i++){
    const d=length*i/(count-1);let point:Point;
    if(d>actual){const a=poly.at(-2)!,b=poly.at(-1)!;point=lerp(a,b,1+(d-actual)/distance(a,b));}
    else {while(segment<poly.length-1&&cumulative[segment]<d)segment++;point=lerp(poly[segment-1],poly[segment],(d-cumulative[segment-1])/(cumulative[segment]-cumulative[segment-1]));}
    points.push({x:Math.round(clamp((point.x-256)/256*5.6,-7.5,7.5)*1000)/1000,z:Math.round(clamp(3.2+(384-point.z)/384*4.8,2,8.5)*1000)/1000});
  }
  return {points,spans,spanDuration};
}
