#!/usr/bin/env python3
"""Small reproducible HTTP load probe; reports measurements, never capacity claims."""
import argparse, concurrent.futures, json, statistics, time, urllib.error, urllib.request
from datetime import datetime, timezone

def main():
    p = argparse.ArgumentParser()
    p.add_argument('--url', default='http://localhost:8080/api/v1/calls/evaluate')
    p.add_argument('--requests', type=int, default=1000)
    p.add_argument('--workers', type=int, default=20)
    args = p.parse_args()
    if args.requests < 1 or args.workers < 1:
        p.error('--requests and --workers must be positive')
    latencies, failures, statuses = [], [], {}
    start = time.perf_counter()
    def send(i):
        now = datetime.now(timezone.utc).isoformat()
        body = {'eventId':f'load-{time.time_ns()}-{i}', 'callId':f'load-call-{i}',
                'occurredAt':now, 'identityVerified':True, 'consentGiven':True,
                'messages':[{'speaker':'AGENT','text':'Hello, how can I help?', 'timestamp':now}]}
        req = urllib.request.Request(args.url, data=json.dumps(body).encode(),
              headers={'Content-Type':'application/json'}, method='POST')
        t = time.perf_counter()
        try:
            with urllib.request.urlopen(req, timeout=10) as response:
                response.read()
                return (time.perf_counter()-t)*1000, response.status, None
        except Exception as exc:
            return (time.perf_counter()-t)*1000, getattr(exc, 'code', 'ERROR'), str(exc)
    with concurrent.futures.ThreadPoolExecutor(max_workers=args.workers) as pool:
        for latency, status, error in pool.map(send, range(args.requests)):
            latencies.append(latency); statuses[str(status)] = statuses.get(str(status), 0)+1
            if error: failures.append(error)
    elapsed = time.perf_counter()-start
    ordered = sorted(latencies)
    def pct(q): return round(ordered[min(len(ordered)-1, int((len(ordered)-1)*q))], 2)
    print(json.dumps({'requests':args.requests,'workers':args.workers,'elapsed_seconds':round(elapsed,3),
      'throughput_requests_per_second':round(args.requests/elapsed,2),
      'latency_ms':{'p50':pct(.50),'p95':pct(.95),'p99':pct(.99),'mean':round(statistics.mean(latencies),2)},
      'statuses':statuses,'errors':len(failures),'sample_errors':failures[:5]}, indent=2))
    if failures: raise SystemExit(1)
if __name__ == '__main__': main()
