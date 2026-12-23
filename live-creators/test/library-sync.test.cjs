const test=require('node:test');
const assert=require('node:assert/strict');
const {randomUUID}=require('node:crypto');

test('only public sources and LIVE choices transfer between clean devices',async()=>{
  const {librarySnapshot,restoreLibrary}=await import('../library-sync.mjs');
  const id=randomUUID(), secret='private-marker';
  const twitch={platform:'twitch',channel:'sample',channelId:'123',cookie:secret};
  const kick={platform:'kick',channel:'sample',token:secret};
  const original=source=>({id:randomUUID(),name:'Sample',preferred:source.platform,sources:{[source.platform]:source}});
  const row={...original(twitch),id,sources:{kick,twitch},separate:true,originals:[original(twitch),original(kick)],login:secret};
  const hiddenUrl='https://www.youtube.com/@Example/live';
  const feed={...original({platform:'youtube',channel:'@Example'}),id:'feed-'+hiddenUrl,fromFeed:true};
  const local={creators:[row],cookies:[secret],session:{password:secret},accountViewing:true,chatHistory:[secret],
    hiddenChannels:{[hiddenUrl]:true,['https://kick.com/test?token='+secret]:true},hiddenFollows:{[feed.id]:feed},
    sourceDefaults:{[id]:{video:'kick',chat:'twitch',password:secret},['login:'+secret]:{video:'kick'}},
    groupVideo:{'kick:sample|twitch:sample':'kick'},blockMouse:false,autoGroup:false,sidebarVisible:true};
  const transfer=JSON.parse(JSON.stringify(librarySnapshot(local,42)));
  assert.ok(!JSON.stringify(transfer).includes(secret));
  const target={creators:[],device:'other'};
  assert.equal(restoreLibrary(target,transfer),true);
  assert.equal(target.creators[0].originals.length,2);
  assert.equal(target.creators[0].sources.twitch.channelId,'123');
  assert.equal(target.hiddenFollows[feed.id].fromFeed,true);
  assert.equal(target.hiddenChannels[hiddenUrl],true);
  assert.deepEqual(target.sourceDefaults[id],{chat:'twitch',video:'kick'});
  assert.equal(target.groupVideo['kick:sample|twitch:sample'],'kick');
  assert.equal(target.accountViewing,undefined);
  assert.equal(target.device,'other');
  assert.deepEqual(librarySnapshot(target,42),transfer);
  assert.equal(restoreLibrary(target,librarySnapshot({creators:[]},41)),false);
  assert.equal(restoreLibrary(target,librarySnapshot({creators:[]},43)),true);
  assert.deepEqual(target.creators,[]);
});

test('only untouched revision-zero desktop examples are discarded',async()=>{
  const {discardUntouchedExamples}=await import('../library-sync.mjs');
  const creators=['NASASpaceflight','Everyday Astronaut','Other'].map(name=>({
    id:randomUUID(),name,preferred:'youtube',
    sources:{youtube:{platform:'youtube',channel:'@'+name.replaceAll(' ','')}}
  }));
  const local={creators,spaceChannelsAdded:true,libraryRevision:0};
  assert.equal(discardUntouchedExamples({...local,libraryRevision:1}),false);
  assert.equal(discardUntouchedExamples({creators}),false);
  assert.equal(discardUntouchedExamples(local),true);
  assert.deepEqual(local.creators,[creators[2]]);
  assert.equal(discardUntouchedExamples(local),false);
});

test('removal preserves unrelated rows and syncs an empty library without resurrecting old channels',async()=>{
  const {removeSavedChannel,librarySnapshot,restoreLibrary}=await import('../library-sync.mjs');
  const [first,second]=['one','two'].map(channel=>({id:randomUUID(),name:channel,preferred:'kick',sources:{kick:{platform:'kick',channel}}}));
  const local={creators:[first,second],sourceDefaults:{[first.id]:{video:'kick'},[second.id]:{chat:'kick'}},
    groupVideo:{[first.id]:'kick'},hiddenChannels:{'https://kick.com/one':true}};
  const before=librarySnapshot(local,1);
  assert.equal(removeSavedChannel(local,first.id),true);
  assert.equal(removeSavedChannel(local,first.id),false);
  assert.deepEqual(local.creators,[second]);
  assert.deepEqual(local.hiddenChannels,{});
  assert.deepEqual(local.groupVideo,{});
  assert.deepEqual(local.sourceDefaults,{[second.id]:{chat:'kick'}});
  assert.equal(removeSavedChannel(local,second.id),true);
  const remote={};
  assert.equal(restoreLibrary(remote,librarySnapshot(local,2)),true);
  assert.equal(restoreLibrary(remote,before),false);
  assert.deepEqual(remote.creators,[]);
});
