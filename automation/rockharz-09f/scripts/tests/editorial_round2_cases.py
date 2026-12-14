"""122 independent scenarios replayed against the selected current tree, without Git or network writes.

Inputs are public captured sources. All invented artists/events exist only in temporary test directories.
The fake source server retains all published articles; include batches may request other bounded subsets.
"""
import base64
import hashlib
import json
import os
import re
import subprocess
import sys
import time
from copy import deepcopy
from datetime import datetime, timedelta, timezone
from pathlib import Path
from unittest.mock import Mock

CASE_RESULTS = []

def digest(buf):
    return hashlib.sha256(buf).hexdigest()

def load(path):
    return json.loads(path.read_bytes())

def store(path, data):
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2)+'\n', encoding='utf-8')

def snapshot(path):
    return {f.relative_to(path).as_posix():digest(f.read_bytes()) for f in path.rglob('*') if f.is_file()}

def run_scenarios(code, root):
    START=time.perf_counter()
    from collections import Counter
    sys.path[0:0]=[str(code/'scripts'),str(code/'scripts/tests')]
    from rockharz_checker.runner import execute_check
    from rockharz_checker.identity import BandIdentityResolver
    from rockharz_checker.band_research import ResearchFetchError
    from fixture_builder import baseline_2027_daily_split_from_assets, build_bands_page_html, write_fixture_set
    base=code/'app/src/main/assets'
    schema=code/'app/src/main/resources/schema'
    names,days=baseline_2027_daily_split_from_assets(base)
    bands=load(base/'bands.json')
    reg=load(base/'id_registry.json')
    resolver=BandIdentityResolver(bands,reg['bands'])
    resol={}
    for name in ['Grave Digger','GRAVE DIIGGER','HANDGEMENG','SKĀLD','IGELS VS. SHARK','Igel vs. Shark']:
        v=resolver.resolve_detailed(name)
        resol[name]=[v.match.band_id,v.match.match_kind] if v.match else ['manual', [f.band_id for f in v.fuzzy_suggestions]]
    def news(body,title='Bandwelle ROCKHARZ 2027',i=501):
        return dict(id=i,slug='meldung-2027',link='https://www.rockharz-festival.com/meldung-'+str(i),title={'rendered':title},content={'rendered':body})
    from rockharz_checker.workflow_state import public_state
    from fixture_builder import build_daily_split_html
    fixture=load(Path(__file__).parent/'fixtures/editorial_round2_2027.json')
    official=fixture['sources']
    reports=fixture['posts']
    assert len(reports)==40 and reports[0]['id']==85605
    wave=next(i for i,post in enumerate(reports) if post['id']==81963)
    for selected in official[0]['data']:
        q=next(p for p in reports if p['id']==selected['id'])
        stable=lambda p: re.sub(r'_ytid_[0-9]+','_ytid_fixed',p['content']['rendered'])
        assert stable(q)==stable(selected),q['slug']
    real_page=official[1]['data'][0]['content']['rendered']
    issue=fixture['initialIssueBody']
    docs=json.loads(issue.split('\n',2)[2])
    def saved_issue(part):
        value=b''.join(base64.b64decode(a['inline']) for a in docs[part]['blocks'])
        return json.loads(value)
    original=saved_issue('checker')
    original['observations']=saved_issue('history')
    assert len(original['observations'])==3
    assert public_state('checker',original)==original
    checks={}
    article_servers={}
    saved_baseline=snapshot(base)
    def run(case,posts=(),lineup=None,st=None,dec=None,pages=(),research=False,proposal=False,*,raw=None,filedata=None,public=False,older=None):
        dr=root/('s'+str(len(checks)))
        fd=write_fixture_set(dr/'f',raw or build_bands_page_html(names if lineup is None else lineup,2027),posts=list(posts),running_order_pages=list(pages))
        server=article_servers.setdefault(st or case,{})
        server.update({p['id']:p for p in posts})
        if older:
            from rockharz_checker.config import WP_RECENT_POSTS_URL
            data=load(fd/'index.json')
            batch=older if isinstance(older,list) else [older]
            server.update({p['id']:p for p in batch})
            address=WP_RECENT_POSTS_URL.split('?')[0]+'/'+str(batch[0]['id'])
            data[address]={'file':'older.json','content_type':'application/json'}
            data[WP_RECENT_POSTS_URL+'&include='+','.join(str(item['id']) for item in batch)]={'file':'batch.json','content_type':'application/json'}
            store(fd/'index.json',data)
            store(fd/'older.json',batch[0])
            store(fd/'batch.json',batch)
        ef=dr/'editorial.json'
        store(ef,dict(schemaVersion=1,decisions=dec or {}, **({'proposalOnly':True} if proposal else {})))
        if filedata is not None:
            ef.write_text(filedata,encoding='utf8')
        mock=Mock()
        mock.fetch_json.side_effect=ResearchFetchError('Offline')
        mock.fetch_text.side_effect=ResearchFetchError('Offline')
        kw=dict(research_new_bands=True,research_fetcher=mock,research_dir=dr/'rs') if research else {}
        state=root/((st or case)+'.json')
        stamp=(datetime(2026,12,13,14,0,tzinfo=timezone.utc)+timedelta(minutes=len(checks))).strftime('%Y-%m-%dT%H:%M:%SZ')
        from rockharz_checker.http_client import FixtureFetcher, FetchResponse
        from urllib.parse import urlsplit, parse_qs
        regular=FixtureFetcher(fd)
        class Server:
            def fetch_json(self,url):
                ids=parse_qs(urlsplit(url).query).get('include')
                if older and ids:
                    selected=[int(v) for v in ids[0].split(',')]
                    rows=[server[i] for i in selected if i in server]
                    return FetchResponse(url,url,200,'application/json',json.dumps(rows)),rows
                return regular.fetch_json(url)
        begin=time.perf_counter()
        r=execute_check(base,schema,dr/'o',fetcher=Server(),
              now_iso=stamp,
              state_file=state,editorial_file=ef, **kw)
        p=r.report_payload
        elapsed=time.perf_counter()-begin
        checks[case]=dict(result=r.status.last_result,exit=r.exit_code, candidate=bool(r.candidate_dir),
             changes=[(v.get('type'),v.get('bandName'),v.get('bandId')) for v in p.get('changes',[])],
             hints=[v.get('code') for v in p.get('reviewHints',[]) if v['severity']!='INFO'],
             new=len(p.get('newObservationIds',[])),open=len(p.get('openReviewIds',[])),
             retained=len(p.get('retainedObservationIds',[])),candidateUnchanged=p.get('candidateUnchanged'),
             blocked=p.get('candidateBlockedBy'),research=(p.get('bandResearch') or {}).get('researchedBandIds', []))
        checks[case]['seconds']=elapsed
        checks[case]['candidateDigest']=r.status.last_successful_snapshot.get('candidateDigest')
        checks[case]['sourceRequests']=p.get('sourceRequests',[])
        checks[case]['observationIds']=sorted(r.status.observations)
        CASE_RESULTS.append({'case':case,'test':'independent_122',**checks[case]})
        if state.exists():
            pr=public_state('checker',load(state))
            assert public_state('checker',pr)==pr
            if public:
                store(state,pr)
            if case.startswith('real-'):
                checks[case]['reviewHistory']=pr.get('observations',{})
                checks[case]['reviewSources']={item.get('sourceUrl',item.get('source','?')):item.get('code') for item in p.get('reviewHints',[]) if item.get('severity')!='INFO'}
        if r.status.last_error:
            checks[case]['error']=r.status.last_error
        return p
    alpha='Morgenfalter Testkapelle'
    beta='Zinnklang Testgruppe'
    generic=news('<p>Line-up mit Accept und Grave Digger.</p>')
    first=run('article',[generic],st='news')
    key=first['openReviewIds'][0]
    run('same',[generic],st='news')
    run('approval',[generic],st='news',dec={key:'APPROVED'})
    run('corrected-body',[news('<p>Line-up mit Accept, Grave Digger und Jinjer.</p>')],st='news',dec={key:'APPROVED'})
    run('corrected-title',[news(generic['content']['rendered'],'Änderung der Bandwelle 2027 – Jinjer')],st='news',dec={key:'APPROVED'})
    run('news-reject-independent',[generic],lineup=names+[beta],dec={key:'REJECTED'})
    run('typo',lineup=names+['GRAVE DIIGGER'])
    run('variants',lineup=names+['HANDGEMENG','SKĀLD','IGELS VS. SHARK'])
    run('two-labels',[news(f'<p>Neu bestätigt: {alpha}</p><p>Neu bestätigt: {beta}</p>')])
    run('comma',[news(f'<p>Neu bestätigt: {alpha}, {beta}</p>')])
    run('ampersand',[news(f'<p>Neu bestätigt: {alpha} &amp; {beta}</p>')])
    run('dot',[news(f'<p>Neu bestätigt: {alpha}.</p>')])
    run('mixed',[news(f'<p>Neu bestätigt: Accept</p><p>Außerdem ist {beta} dabei.</p>')])
    run('title-year',[news(f'<p>Neu bestätigt: {alpha}</p>',title='Update für 2026')])
    run('duplicate',[news(f'<p>Neu bestätigt: {alpha}</p>'),news(f'<p>Neu bestätigt: {alpha}</p>',i=502)])
    run('rename-existing',[news('<p>Accept heißt jetzt Jinjer</p>')],lineup=names)
    multi=run('two-changes',lineup=names+[alpha,beta],st='multi')
    change=next(e['changeId'] for e in multi['changes'] if e['bandName']==alpha)
    run('change-reject-independent',lineup=names+[alpha,beta],st='multi',dec={change:'REJECTED'},research=True)
    run('only-valid-left',lineup=names+[beta],st='multi',dec={change:'REJECTED'})
    run('typo-with-approval',lineup=names+['GRAVE DIIGGER'],dec={key:'APPROVED'})
    run('known-pair',[news('<p>Neu bestätigt: Accept, Jinjer</p>')])
    run('known-pair-und',[news('<p>Neu bestätigt: Accept und Jinjer</p>')])
    run('known-pair-complex',[news('<p>Neu bestätigt: Accept, Jinjer und Korpiklaani</p>')])
    run('known-pair-linebreak',[news('<p>Neu bestätigt: Accept<br>Jinjer</p>')])
    run('unknown-linebreak',[news(f'<p>Neu bestätigt: {alpha}<br>{beta}</p>')])
    run('article-title-approval',[news(generic['content']['rendered'],title='Neue Bands 2027: Weitere Acts bestätigt')],st='news',dec={key:'APPROVED'})
    run('news-only-repeat',[news(f'<p>Neu bestätigt: {alpha}</p>')],st='solo')
    run('feed-gap',lineup=names+[alpha],st='solo')
    run('lineup-and-original-news',[news(f'<p>Neu bestätigt: {alpha}</p>')],lineup=names+[alpha],st='solo')
    run('two-labels-plus-unparsed',[news(f'<p>Neu bestätigt: {alpha}</p><p>Bestätigte Band: {beta}</p><li>Ein weiterer Testname</li>')])
    run('known-variant-multiple',[news('<p>Neu bestätigt: IGELS VS. SHARK</p><p>Neu bestätigt: HÅNDGEMENG</p>')])
    run('year-other',[news(f'<p>Neu bestätigt: {alpha}</p>',title='Neue Bands 2026',i=503) | {'slug':'neue-bands-2026'}])
    run('known-pair-split',[news('<p>Neu bestätigt: Accept</p><p>Neu bestätigt: Jinjer</p>')])
    run('news-different-url',[generic|{'link':'https://www.rockharz-festival.com/neuer-pfad'}],st='news',dec={key:'APPROVED'})
    run('news-restore-original',[generic],st='news',dec={key:'APPROVED'})
    run('two-unknown-and',[news(f'<p>Neu bestätigt: {alpha} und {beta}</p>')])
    run('common-separator-known',[news('<p>Neu bestätigt: Accept / Jinjer</p>')])
    run('typo-real-list',lineup=[n if n.lower()!='grave digger' else 'GRAVE DIIGGER' for n in names])
    run('punctuation-remains-known',[news('<p>Neu bestätigt: Igel vs. Shark</p>')])
    run('combined-title-and-body',[news(f'<p>Neu bestätigt: {alpha}</p>',title=f'Neue Bands 2027: {alpha} und {beta}')])
    run('gwarx',[news('<p>Neu bestätigt: Gwarx</p>')])
    run('headliner-text-year',[news('<p>AMON AMARTH sind Headliner beim ROCKHARZ 2027!</p>',title='HEADLINER-ALARM!')|{'slug':'headliner-alarm'}])
    run('headliner-text-year-ambiguous',[news('<p>Rückblick ROCKHARZ 2026. Headliner beim ROCKHARZ 2027?</p>',title='HEADLINER-ALARM!')|{'slug':'headliner-alarm'}])
    run('no-year',[news('<p>Neu bestätigt: Ein Synthetischer Name</p>',title='Neue Bands')|{'slug':'neue-bands'}])
    run('mixed-existing-new',[news(f'<p>Neu bestätigt: Accept und {alpha}</p>')])
    run('punctuation-known',[news('<p>Neu bestätigt: Accept.</p>')])
    run('missing',[ ],lineup=[n for n in names if n!='Arch Enemy'])
    run('rejected-but-corrected',[news(f'<p>Neu bestätigt: {alpha}</p>')],dec={key:'REJECTED'})
    run('proposal-only',[generic],dec={key:'APPROVED'},proposal=True)
    run('same-after-rejection',[generic],st='rejection',dec={key:'REJECTED'})
    run('title-after-rejection',[news(generic['content']['rendered'],'Bandwelle 2027 – Jinjer')],st='rejection',dec={key:'REJECTED'})
    # End-to-end replay, starting with the public checkpoint from the two manual runs.
    store(root/'from-issue.json',original)
    real=run('real-issue',reports,raw=real_page,st='from-issue',public=True)
    again=run('real-repeat',reports,raw=real_page,st='from-issue',public=True)
    approved={k:'APPROVED' for k in real.get('openReviewIds',[])}
    run('real-decision',reports,raw=real_page,dec=approved,st='from-issue',public=True)
    run('real-repeat-closed',reports,raw=real_page,dec=approved,st='from-issue',public=True)
    after=(root/'from-issue.json').read_bytes()
    def replay(name,posts,choices):
        (root/'from-issue.json').write_bytes(after)
        return run(name,posts,raw=real_page,dec=choices,st='from-issue',public=True)
    replay('real-lost-register',reports,{})
    replay('real-incomplete',reports,dict(list(approved.items())[1:]))
    reformatted=deepcopy(reports)
    reformatted[wave]['content']['rendered']='<div class="container">'+reformatted[wave]['content']['rendered']+'</div>'
    replay('real-layout-only',reformatted,approved)
    original_embed=deepcopy(reports)
    original_embed[next(i for i,p in enumerate(reports) if p['id']==84153)]=next(p for p in official[0]['data'] if p['id']==84153)
    replay('real-video-embed',original_embed,approved)
    titleedit=deepcopy(reports)
    titleedit[wave]['title']['rendered']+=' – eine weitere Testgruppe dabei'
    replay('real-title',titleedit,approved)
    bodyedit=deepcopy(reports)
    bodyedit[wave]['content']['rendered']+='<p>Zusätzlich ist eine weitere Testgruppe dabei.</p>'
    replay('real-body',bodyedit,approved)
    missing=deepcopy(reports)
    del missing[wave]
    replay('real-article-disappears',missing,approved)
    for label,older in [('unchanged',reports[wave]),('title',titleedit[wave])]:
        (root/'from-issue.json').write_bytes(after)
        run('real-off-page-'+label,missing,raw=real_page,dec=approved,st='from-issue',public=True,older=older)
    # Verify both commands used by the GitHub workflow while replacing gh with an offline Issue in memory.
    from unittest.mock import patch
    import runpy
    calls=[]
    issue_doc={'body':issue,'title':'ROCKHARZ 09F – Maschinenzustand','locked':True,'comments':0}
    comments=[]
    def fake_gh(argv, **kwargs):
        assert argv[:3]==['gh','api','--method'],argv
        method,route=argv[3:5]
        prefix='repos/offline/festival/issues/1'
        calls.append([method,route])
        payload=json.loads(kwargs.get('input') or b'{}')
        if method=='GET' and route==prefix: value=issue_doc
        elif method=='GET' and route.startswith(prefix+'/comments?'): value=comments
        elif method=='GET' and '/issues/comments/' in route: value=comments[int(route.split('/')[-1])-1]
        elif method=='PATCH' and route==prefix:
            issue_doc['body']=payload['body']
            value=issue_doc
        elif method=='POST' and route==prefix+'/comments':
            value={'id':len(comments)+1,'user':{'login':'github-actions[bot]'},'issue_url':'https://api.github.com/'+prefix,'body':payload['body']}
            comments.append(value)
            issue_doc['comments']=len(comments)
        else: raise AssertionError(argv)
        return subprocess.CompletedProcess(argv,0,stdout=json.dumps(value).encode(),stderr=b'')
    def simulate_cli(cmd,directory):
        script=code/'scripts/rockharz_checker/workflow_state.py'
        with patch.object(subprocess,'run',side_effect=fake_gh), patch.object(os,'environ',{'GITHUB_REPOSITORY':'offline/festival','STATE_ISSUE':'1'}), patch.object(sys,'argv',[str(script),cmd,str(directory)]), patch.object(sys,'path',[str(script.parent)]+[p for p in sys.path if not p.startswith(str(code))]):
            runpy.run_path(str(script),run_name='__main__')
    cli={'calls':calls}
    try:
        simulate_cli('restore',root/'offline1')
        cli['restoreOriginal']=load(root/'offline1/checker_status.json')==original
        (root/'offline1/checker_status.json').write_bytes(after)
        simulate_cli('save',root/'offline1')
        cli['save']=True
        simulate_cli('restore',root/'offline2')
        cli['restoredUnchanged']=load(root/'offline2/checker_status.json')==json.loads(after)
    except Exception as exc:
        cli['error']=type(exc).__name__+': '+str(exc)[:280]

    head=next(i for i in reports if i['slug']=='headliner-alarm')
    run('real-headliner', [head],lineup=[n for n in names if n!='Amon Amarth'])
    other='Dritte Testkapelle'
    for k,txt in [('pipe',' | '),('plus',' + '),('semikolon','; '),('slash',' / '),('and',' and '),('entity',' &amp; '),('with',' sowie ')]:
        run('list-'+k,[news('<p>Neu bestätigt: Accept'+txt+'Jinjer</p>')])
    run('two-known-list',[news('<p>Neu bestätigt:</p><ul><li>Accept</li><li>Jinjer</li></ul>')])
    run('three-mixed',[news(f'<p>Neu bestätigt: Accept</p><p>Bestätigte Band: {alpha}</p><p>Außerdem freuen wir uns auf {beta}!</p>')])
    run('more-than-two',[news(f'<p>Neu bestätigt: {alpha}</p><ul><li>{beta}</li><li>{other}</li></ul>')])
    run('known-with-extra',[news(f'<p>Neu bestätigt: Accept, {alpha}</p>')])
    run('unknown-prose',[news(f'<p>Neu bestätigt: {alpha} wird am Samstag dabei sein.</p>')])
    run('news-linebreak-with-label',[news(f'<p>Neu bestätigt: {alpha}<br/>Bestätigte Band: {beta}</p>')])
    run('announcement-with-html',[news('<p>Neu bestätigt: <b>Accept</b>, <b>Jinjer</b></p>')])
    run('news-title-artist-only',[news('<p>Freut euch mit uns.</p>',title='Neu bestätigt für das ROCKHARZ 2027: Jinjer und eine neue Gruppe')])
    run('year-text-only',[news(f'<p>Beim ROCKHARZ 2027 auf der Bühne</p><p>Neu bestätigt: {alpha}</p>',title='Headliner')|{'slug':'headliner'}])
    run('year-in-text-previous',[news(f'<p>Beim ROCKHARZ 2026 auf der Bühne</p><p>Neu bestätigt: {alpha}</p>')])
    run('year-in-text-historical',[news(f'<p>Beim ROCKHARZ 2025 auf der Bühne</p><p>Neu bestätigt: {alpha}</p>')])
    run('unrelated-stamp',[news(f'<p>Veröffentlicht am 07.01.2027.</p><p>Neu bestätigt: {alpha}</p>',title='Neuigkeiten')|{'slug':'neuigkeiten'}])
    run('url-year-only',[news(f'<p>Neu bestätigt: {alpha}</p>',title='Neuigkeiten')|{'link':'https://www.rockharz-festival.com/bandwelle-2027','slug':'neuigkeiten'}])
    run('rename-only',[news('<p>Accept heißt jetzt Morgenfalter.</p>')])
    run('replacement',[news('<p>Absage: Arch Enemy</p><p>Ersatzband: Morgenfalter Testkapelle</p>','Absage ROCKHARZ 2027')],lineup=[n for n in names if n!='Arch Enemy'])
    run('replacement-is-known',[news('<p>Absage: Arch Enemy</p><p>Ersatzband: Accept</p>','Absage ROCKHARZ 2027')],lineup=[n for n in names if n!='Arch Enemy'])
    run('replacement-conflict',[news('<p>Absage: Arch Enemy</p>','Absage ROCKHARZ 2027'),news(build_daily_split_html(days),'Tagesaufteilung ROCKHARZ 2027',i=500)])
    run('replacement-multi',[news('<p>Absage: Arch Enemy</p><p>Ersatzband: Accept, Jinjer</p>','Absage ROCKHARZ 2027')],lineup=[n for n in names if n!='Arch Enemy'])
    for label,rname in [('with-und','Accept und Jinjer'),('official-period','Igel vs. Shark'),('full-name','Amon Amarth'),('umlaut','Håndgemeng'),('same','Arch Enemy'),('alias','IGELS VS. SHARK')]:
        run('replacement-'+label,[news(f'<p>Absage: Arch Enemy</p><p>Ersatzband: {rname}</p>','Absage ROCKHARZ 2027')],lineup=[n for n in names if n!='Arch Enemy'])
    run('menu-is-not-a-band',[news('<p>Neu bestätigt: Accept</p><p>Weitere Informationen</p><ul><li>Ticketshop</li><li>Parkplatz</li></ul>')])
    run('two-acts-plus-prose',[news('<p>Neu bestätigt: Accept + Jinjer</p><p>Tickets sind erhältlich.</p>')])
    run('name-on-its-own',[news('<p>Neu bestätigt: Igel vs. Shark</p>')])
    run('changed-heading-still-clear',[news('<p>Neu bestätigt: Accept</p>','Neue Bands 2027 – Accept und Jinjer')])
    run('non-headliner-label',[news('<p>Beim ROCKHARZ 2027.</p><p>Neu bestätigt: Accept</p><p>Auf der Bühne ist auch eine weitere Gruppe.</p>',title='Gespannt auf den Sommer')|{'slug':'gespannt-auf-den-sommer'}])
    marker=news('<p>Bericht über den Aufbau.</p>','Helfer',i=897)
    batch=[news('<p>Line-up Accept.</p>',i=i) for i in range(100,121)]
    run('rotation-21',[marker]+batch,st='rotation',public=True)
    run('rotation-a',[marker],st='rotation',older=batch[:20],public=True)
    run('rotation-b',[marker],st='rotation',older=batch[-1:]+batch[:19],public=True)
    batch[-1]=news(f'<p>Neu bestätigt: {alpha}</p>',i=120)
    run('rotation-new-start',[marker]+batch,st='rotation2',public=True)
    run('rotation-new-a',[marker],st='rotation2',older=batch[:20],public=True)
    run('rotation-new-b',[marker],st='rotation2',older=batch[-1:]+batch[:19],public=True)
    fp=run('rotation-rejection-begin',[marker]+batch,st='rotation3',public=True)
    if fp.get('changes'):
        decisions={fp['changes'][0]['changeId']:'REJECTED'}
        for suffix,posts,old in [('both',[marker]+batch,None),('partial',[marker],batch[:20]),('next',[marker],batch[-1:]+batch[:19])]:
            run('rotation-rejection-'+suffix,posts,st='rotation3',lineup=names+[beta],dec=decisions,older=old,public=True)
    run('same-text-start',[news('<p>Neu bestätigt: Accept</p>','Neue Bands 2027 – Accept')],st='titlenew',public=True)
    run('same-text-new-artist',[news('<p>Neu bestätigt: Accept</p>',f'Neue Bands 2027 – Accept und {alpha}')],st='titlenew',public=True)
    run('previously-known-but-different-title',[news(generic['content']['rendered'],title='Weitere Informationen zum ROCKHARZ 2027')],st='news',dec={key:'APPROVED'})
    run('malformed-version',[generic],filedata=json.dumps(dict(schemaVersion=True,decisions={key:'APPROVED'})))
    run('unknown-field',[generic],filedata=json.dumps(dict(schemaVersion=1,draft=True,decisions={key:'APPROVED'})))
    run('bad-decision',[generic],filedata=json.dumps(dict(schemaVersion=1,decisions={key:'APPROVE'})))
    run('unsupported-key',[generic],filedata=json.dumps(dict(schemaVersion=1,decisions={'?':'REJECTED'})))
    run('duplicate-key',[generic],filedata='{"schemaVersion":1,"decisions":{"'+key+'":"REJECTED","'+key+'":"APPROVED"}}')
    run('existing-shortname',[news('<p>Neu bestätigt: Gwar</p>')])
    run('similar-shortname',[news('<p>Neu bestätigt: Gwarr</p>')])
    run('known-variant-dot',[news('<p>Neu bestätigt: Igel vs. Shark.</p>')])
    for candidate in ('Templar & Tonic','Brot und Rosen','Sonne, Mond und Sterne','AC/DC','Eyes + Ears'):
        m=BandIdentityResolver(bands+[{'bandId':'fixture_punct','name':candidate}],reg['bands']).resolve_detailed(candidate)
        resol[candidate]=[m.match.band_id,m.match.match_kind] if m.match else ['manual',list(m.ambiguous_band_ids)]
    ambiguous=BandIdentityResolver(bands+[{'bandId':'fixture_collision','name':'IGELS VS. SHARK'}],reg['bands'])
    resolved=ambiguous.resolve_detailed('IGELS VS. SHARK')
    resol['synthetic-collision']=[resolved.match.band_id,resolved.match.match_kind] if resolved.match else ['manual',list(resolved.ambiguous_band_ids)]

    assert snapshot(base)==saved_baseline
    return {'scenarios':checks, 'resolution':resol, 'workflowEntrypoint':cli,
            'durationSeconds':time.perf_counter()-START, 'baselineUnchanged':True}
