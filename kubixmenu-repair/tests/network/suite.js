'use strict'
const {createClient}=require('./test-client');
const c=createClient({host:'127.0.0.1',port:19141,username:'MenuBotRecheck',offline:true,version:'1.26.60',skipPing:true,transport:'nethernet',nethernet:{networkId:1n,signalling:'lan',testHttpPort:19141},connectTimeout:20000});
const start=Date.now(), stringify=o=>JSON.stringify(o,(_,v)=>typeof v==='bigint'?String(v):v), log=(...a)=>console.log(Date.now()-start,...a), wait=ms=>new Promise(r=>setTimeout(r,ms));
let current=null, content=null, repeats=0, openings=[], responses=[], texts=[], sequence=0, handshake='simulate', retries=0, testStage='';
c.on('error',e=>{log('ERROR',e.stack);process.exitCode=1}); c.on('kick',p=>{log('KICK',stringify(p));process.exitCode=1});
c.on('container_open',p=>{
 if(p.window_id!==current){current=p.window_id; content=null;repeats=0;openings.push({id:current,at:Date.now()});}
 repeats++; retries++;
 if(handshake==='simulate'){
  if(repeats<=2)setTimeout(()=>c.write('container_close',{window_id:'none',window_type:'none',server:false}),5);
  else if(repeats===3) {setTimeout(()=>c.write('packet_violation_warning',{violation_type:-1,severity:'warning',packet_id:156,reason:'simulated'}),5);setTimeout(()=>c.write('container_close',{window_id:'none',window_type:'none',server:false}),8)}
 }
});
c.on('inventory_content',p=>{if(p.window_id===current){content=p.input;log('CONTENT',testStage,'id='+current,'slots='+content.length)}});
c.on('item_stack_response',p=>{responses.push(p);log('STACK_RESPONSE',testStage,stringify(p))});
c.on('text',p=>{texts.push(p.message); log('TEXT',testStage,p.message)});
c.on('container_close',p=>{log('CLOSE',testStage,stringify(p));if(p.server)setTimeout(()=>c.write('container_close',{window_id:p.window_id,window_type:p.window_type,server:false}),15)});
function command(s){log('COMMAND',s);c.write('command_request',{command:'/'+s,origin:{type:'player',uuid:'00000000-0000-0000-0000-000000000000',request_id:'',player_entity_id:0n},internal:false,version:'Latest'})}
async function until(fn,label,ms=10000){const end=Date.now()+ms;while(Date.now()<end){if(fn())return;await wait(10)}throw Error('TIMEOUT '+label)}
function click(slot){let item=content?.[slot];if(!item||!item.network_id)throw Error('Empty slot '+slot);sequence++;log('CLICK',testStage,'id='+current,'slot='+slot,'item='+item.network_id,'stack='+item.stack_id);c.write('item_stack_request',{requests:[{request_id:-sequence,actions:[{type_id:'take',legacy_type_id:0,count:1,source:{slot_type:{container_id:'container'},slot,stack_id:item.stack_id},destination:{slot_type:{container_id:'cursor'},slot:0,stack_id:0}}],custom_names:[],cause:'chat_public'}]})}
async function open(cmd,size){let previous=openings.length;testStage=cmd;command(cmd);await until(()=>openings.length>previous&&content?.length===size,cmd+' '+size); await until(()=>repeats>=3,cmd+' retry'); await wait(200);if(!content||content.length!==size)throw Error('bad size for '+cmd);log('OPEN_OK',cmd,size,'id='+current)}
async function close(){let id=current;log('CLIENT_CLOSE',id);c.write('container_close',{window_id:id,window_type:'container',server:false});await wait(350);current=null;content=null;repeats=0}
async function run(){
 await new Promise((resolve,reject)=>{c.once('spawn',resolve);setTimeout(()=>reject(Error('spawn timeout')),50000)});log('SPAWN');await wait(500);
 const menus=[['menu',27],['testmenu',27],['shop',54],['donatearmor',54],['donatebooks',54],['donateitems',54],['donatepotions',54],['donatespawners',54],['donatespheres',54],['donatetalismans',54],['donatetools',54],['donatevaluable',54],['donateweapons',54]];
 for(const [cmd,size] of menus){await open(cmd,size);await close()}
 // Verify clicks before and after artificial confirmation on a price-bearing item.
 testStage='pending-purchase';handshake='silent';let previous=openings.length;command('donatearmor');await until(()=>openings.length>previous&&content?.length===54,'pending-purchase');click(12);await wait(150);if(texts.some(t=>typeof t==='string'&&t.includes('Покупка')&&t.includes('завершена')))throw Error('Pending click made a purchase');log('PENDING_CLICK_DONE');
 testStage='confirmed-purchase';c.write('packet_violation_warning',{violation_type:-1,severity:'warning',packet_id:156,reason:'simulated'});await wait(300);click(12);await until(()=>texts.some(t=>typeof t==='string'&&t.includes('Покупка')&&t.includes('завершена')),'confirmed purchase',5000);await wait(400);await close();
 log('ALL_SCENARIOS_COMPLETE',stringify({menus:menus.length,retries,responses:responses.length}));c.close();await wait(1000);process.exit(process.exitCode||0)
}
run().catch(e=>{log('FAILED',e.stack);c.close();setTimeout(()=>process.exit(1),500)})
