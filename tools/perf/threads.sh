#!/usr/bin/env bash
# Which threads use the processor: threads.sh <profile> [seconds]. Percent of one core.
P=$(cat "$1/pid"); s=${2:-6}; d() { jcmd "$P" Thread.print | tr -d '\r' | perl -ne 'print "$2 $1\n" if /^"([^"]+)".*?cpu=([\d.]+)ms/'; }
d > /tmp/ta; sleep "$s"; d > /tmp/tb
perl -e 'open A,"/tmp/ta";while(<A>){/^(\S+) (.*)/;$a{$2}+=$1} open B,"/tmp/tb";while(<B>){/^(\S+) (.*)/;$b{$2}+=$1} for(sort{($b{$b}-($a{$b}//0))<=>($b{$a}-($a{$a}//0))}keys %b){$v=($b{$_}-($a{$_}//0))/10/'"$s"';printf "%5.1f%% %s\n",$v,$_ if $v>0.4}' | head -${3:-12}
