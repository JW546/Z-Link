"""Probe the running frontend proxy, not just compiled classes. No location is submitted."""
import json
import urllib.request
for text in ['我想去吾悦广场', '我要去天奇广场']:
    body=json.dumps({'text':text},ensure_ascii=False).encode('utf-8')
    req=urllib.request.Request('http://127.0.0.1:5173/api/agent/plan',data=body,headers={'Content-Type':'application/json'})
    with urllib.request.urlopen(req,timeout=45) as response:
        result=json.load(response)
    trace=result.get('dashboardTrace') or {}
    print(json.dumps({'input':text,'structuredTarget':(result.get('structuredDsl') or {}).get('target'),'traceTarget':(trace.get('dslTaskContract') or {}).get('target'),'mapDestination':((result.get('mapOverlay') or {}).get('destination') or {}).get('label')},ensure_ascii=True),flush=True)
    expected='吾悦广场' if '吾悦' in text else '天奇广场'
    assert (result.get('structuredDsl') or {}).get('target') == expected, 'Running API contract still uses a different destination'
    assert (trace.get('dslTaskContract') or {}).get('target') == expected, 'Running display contract disagrees with user destination'
